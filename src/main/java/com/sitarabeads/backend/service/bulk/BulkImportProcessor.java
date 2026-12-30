package com.sitarabeads.backend.service.bulk;

import com.sitarabeads.backend.entity.*;
import com.sitarabeads.backend.repository.BulkImportJobRepository;
import com.sitarabeads.backend.repository.RoleRepository;
import com.sitarabeads.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * One virtual thread reads the file and writes to the DB.
 * Password hashing also runs on virtual threads (unbounded, cheap).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BulkImportProcessor {

    /** Roles a CSV is allowed to assign. */
    private static final Set<String> IMPORTABLE_ROLES = Set.of("USER");

    private final BulkImportJobRepository jobRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final BulkFileParser fileParser;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.bulk-import.batch-size:1000}")
    private int batchSize;

    @Value("${app.bulk-import.public-dir:./data/public-results}")
    private String publicDir;

    private static final class Counts {
        long total, success, failed;
    }

    private record Pending(ImportRow row, String email, Set<Role> roles) {}

    private record Hashed(Pending pending, String hash) {}

    @Async("bulkImportExecutor")
    public void processAsync(UUID jobId) {
        // Called after commit, so the row is already visible: no sleep or retry.
        BulkImportJob job = jobRepository.findById(jobId).orElse(null);
        if (job == null) {
            log.error("Bulk import job not found: {}", jobId);
            return;
        }
        job.setStatus(BulkImportStatus.PROCESSING);
        job.setStartedAt(Instant.now());
        job = jobRepository.save(job);

        Path source = Path.of(job.getStoragePath());
        // Random name, so the link cannot be guessed from the job id
        Path result = Path.of(publicDir).toAbsolutePath().normalize()
                .resolve(UUID.randomUUID() + ".csv");
        Counts counts = new Counts();

        // Virtual-thread-per-task executor – perfect for CPU-light but blocking work
        // (BCrypt/Argon2 hashing). No fixed size needed.
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            String error = null;

            try {
                Files.createDirectories(result.getParent());
            } catch (IOException e) {
                log.error("Cannot create result folder", e);
            }

            try (CSVPrinter printer = new CSVPrinter(
                    Files.newBufferedWriter(result, StandardCharsets.UTF_8),
                    CSVFormat.DEFAULT.builder()
                            .setHeader("row", "name", "email", "status", "message")
                            .build())) {

                Map<String, Role> roles = loadRoles();
                Set<String> seenEmails = new HashSet<>(); // duplicates inside the file
                List<ImportRow> batch = new ArrayList<>(batchSize);

                fileParser.parse(source, job.getOriginalFilename(), row -> {
                    batch.add(row);
                    if (batch.size() >= batchSize) {
                        processBatch(batch, roles, seenEmails, pool, printer, counts, jobId);
                        batch.clear();
                    }
                });
                if (!batch.isEmpty()) {
                    processBatch(batch, roles, seenEmails, pool, printer, counts, jobId);
                }
            } catch (Exception e) {
                log.error("Bulk import {} failed", jobId, e);
                error = String.valueOf(e.getMessage());
            }

            finish(jobId, result, counts, error);
        }
    }

    private void processBatch(List<ImportRow> batch, Map<String, Role> roles,
                              Set<String> seenEmails, ExecutorService pool,
                              CSVPrinter printer, Counts counts, UUID jobId) {
        List<RowResult> results = new ArrayList<>(batch.size());
        List<Pending> candidates = new ArrayList<>(batch.size());

        // 1. Cheap checks first
        for (ImportRow row : batch) {
            String email = row.getEmail() == null ? null
                    : row.getEmail().trim().toLowerCase(Locale.ROOT);
            Set<Role> userRoles = resolveRoles(row.getRoles(), roles);

            if (row.getName() == null || row.getName().isBlank()) {
                results.add(result(row, email, "FAIL", "Name is required"));
            } else if (email == null || !email.contains("@")) {
                results.add(result(row, email, "FAIL", "Valid email is required"));
            } else if (row.getPassword() == null || row.getPassword().length() < 6) {
                results.add(result(row, email, "FAIL", "Password must be at least 6 characters"));
            } else if (userRoles == null) {
                results.add(result(row, email, "FAIL", "Role not allowed"));
            } else if (!seenEmails.add(email)) {
                results.add(result(row, email, "FAIL", "Duplicate email in file"));
            } else {
                candidates.add(new Pending(row, email, userRoles));
            }
        }

        // 2. One query per batch instead of one per row
        Set<String> existing = candidates.isEmpty() ? Set.of()
                : userRepository.findExistingEmails(
                candidates.stream().map(Pending::email).toList());

        // 3. Hash in parallel on virtual threads (no transaction / DB connection held)
        List<Callable<Hashed>> tasks = new ArrayList<>();
        for (Pending p : candidates) {
            if (existing.contains(p.email())) {
                results.add(result(p.row(), p.email(), "FAIL", "Email already registered"));
            } else {
                tasks.add(() -> new Hashed(p, passwordEncoder.encode(p.row().getPassword())));
            }
        }

        List<Hashed> hashed = new ArrayList<>(tasks.size());
        try {
            for (Future<Hashed> f : pool.invokeAll(tasks)) {
                hashed.add(f.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Import interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Password hashing failed", e);
        }

        // 4. Save the batch; only report PASS after the commit
        save(hashed, results);

        results.sort(Comparator.comparingLong(RowResult::getRowNumber));
        long passed = results.stream().filter(r -> "PASS".equals(r.getStatus())).count();
        long failed = results.size() - passed;
        try {
            for (RowResult r : results) {
                printer.printRecord(r.getRowNumber(), r.getName(), r.getEmail(),
                        r.getStatus(), r.getMessage());
            }
            printer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        counts.total += results.size();
        counts.success += passed;
        counts.failed += failed;
        transactionTemplate.executeWithoutResult(s ->
                jobRepository.incrementCounts(jobId, results.size(), passed, failed));
    }

    private void save(List<Hashed> hashed, List<RowResult> results) {
        try {
            transactionTemplate.executeWithoutResult(s ->
                    userRepository.saveAll(hashed.stream().map(this::toUser).toList()));
            hashed.forEach(h -> results.add(
                    result(h.pending().row(), h.pending().email(), "PASS", "Created")));
        } catch (DataIntegrityViolationException batchFailure) {
            // One bad row rolled back the batch: retry one by one with fresh objects
            for (Hashed h : hashed) {
                Pending p = h.pending();
                try {
                    userRepository.save(toUser(h));
                    results.add(result(p.row(), p.email(), "PASS", "Created"));
                } catch (DataIntegrityViolationException e) {
                    results.add(result(p.row(), p.email(), "FAIL",
                            "Rejected by database (duplicate or invalid value)"));
                }
            }
        }
    }

    private User toUser(Hashed h) {
        return User.builder()
                .name(h.pending().row().getName().trim())
                .email(h.pending().email())
                .passwordHash(h.hash())
                .roles(new HashSet<>(h.pending().roles()))
                .build();
    }

    private Map<String, Role> loadRoles() {
        roleRepository.findByName("USER").orElseGet(() -> roleRepository.save(
                Role.builder().name("USER").description("Default").build()));
        return roleRepository.findAll().stream()
                .filter(r -> IMPORTABLE_ROLES.contains(r.getName()))
                .collect(Collectors.toMap(Role::getName, r -> r));
    }

    /** Returns null if any requested role is not allowed. */
    private Set<Role> resolveRoles(String csv, Map<String, Role> roles) {
        Set<Role> out = new HashSet<>();
        if (csv != null) {
            for (String part : csv.split("[,;|]")) {
                String name = part.trim().toUpperCase(Locale.ROOT);
                if (name.isEmpty()) continue;
                Role role = roles.get(name);
                if (role == null) return null;
                out.add(role);
            }
        }
        if (out.isEmpty()) out.add(roles.get("USER"));
        return out;
    }

    private RowResult result(ImportRow row, String email, String status, String message) {
        return RowResult.builder()
                .rowNumber(row.getRowNumber())
                .name(row.getName())
                .email(email)
                .status(status)
                .message(message)
                .build();
    }

    private void finish(UUID jobId, Path result, Counts c, String error) {
        jobRepository.findById(jobId).ifPresent(j -> {
            j.setTotalRows(c.total);
            j.setProcessedRows(c.total);
            j.setSuccessRows(c.success);
            j.setFailedRows(c.failed);
            j.setStatus(error == null ? BulkImportStatus.COMPLETED : BulkImportStatus.FAILED);
            j.setErrorMessage(error == null ? null
                    : error.substring(0, Math.min(error.length(), 2000)));
            j.setResultPath(Files.exists(result) ? result.toAbsolutePath().toString() : null);
            j.setCompletedAt(Instant.now());
            jobRepository.save(j);
        });
    }
}