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
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Async worker: streams the uploaded file, processes rows in parallel batches,
 * writes a pass/fail result CSV, and updates job counters.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BulkImportProcessor {

    private final BulkImportJobRepository jobRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final BulkFileParser fileParser;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.bulk-import.batch-size:500}")
    private int batchSize;

    @Value("${app.bulk-import.worker-threads:4}")
    private int workerThreads;

    @Async("bulkImportExecutor")
    public void processAsync(UUID jobId) {
        log.info("Bulk import worker started for job {}", jobId);
        BulkImportJob job = null;
        // Retry a few times in case of rare replication/visibility lag
        for (int i = 0; i < 10; i++) {
            job = jobRepository.findById(jobId).orElse(null);
            if (job != null) {
                break;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        if (job == null) {
            log.error("Bulk import job not found after retries: {}", jobId);
            return;
        }

        job.setStatus(BulkImportStatus.PROCESSING);
        job.setStartedAt(Instant.now());
        jobRepository.save(job);
        log.info("Bulk import job {} status=PROCESSING file={}", jobId, job.getOriginalFilename());

        Path source = Path.of(job.getStoragePath());
        Path result = Path.of(job.getStoragePath() + ".result.csv");

        AtomicLong total = new AtomicLong();
        AtomicLong success = new AtomicLong();
        AtomicLong failed = new AtomicLong();

        ExecutorService pool = Executors.newFixedThreadPool(Math.max(2, workerThreads));
        try (BufferedWriter writer = Files.newBufferedWriter(result, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("row", "name", "email", "status", "message")
                     .build())) {

            List<ImportRow> batch = new ArrayList<>(batchSize);
            Object writeLock = new Object();

            fileParser.parse(source, job.getOriginalFilename(), row -> {
                batch.add(row);
                if (batch.size() >= batchSize) {
                    flushBatch(new ArrayList<>(batch), pool, printer, writeLock, success, failed, total, jobId);
                    batch.clear();
                }
            });
            if (!batch.isEmpty()) {
                flushBatch(new ArrayList<>(batch), pool, printer, writeLock, success, failed, total, jobId);
            }

            // Wait for remaining tasks
            pool.shutdown();
            if (!pool.awaitTermination(2, TimeUnit.HOURS)) {
                pool.shutdownNow();
            }

            job = jobRepository.findById(jobId).orElse(job);
            job.setTotalRows(total.get());
            job.setProcessedRows(total.get());
            job.setSuccessRows(success.get());
            job.setFailedRows(failed.get());
            job.setResultPath(result.toAbsolutePath().toString());
            job.setStatus(BulkImportStatus.COMPLETED);
            job.setCompletedAt(Instant.now());
            jobRepository.save(job);
            log.info("Bulk import {} completed: total={} success={} failed={}",
                    jobId, total.get(), success.get(), failed.get());

        } catch (Exception e) {
            log.error("Bulk import {} failed", jobId, e);
            pool.shutdownNow();
            jobRepository.findById(jobId).ifPresent(j -> {
                j.setStatus(BulkImportStatus.FAILED);
                j.setErrorMessage(truncate(e.getMessage(), 2000));
                j.setCompletedAt(Instant.now());
                j.setResultPath(Files.exists(result) ? result.toAbsolutePath().toString() : null);
                jobRepository.save(j);
            });
        }
    }

    private void flushBatch(
            List<ImportRow> batch,
            ExecutorService pool,
            CSVPrinter printer,
            Object writeLock,
            AtomicLong success,
            AtomicLong failed,
            AtomicLong total,
            UUID jobId
    ) {
        // Process batch in parallel chunks of ~worker size
        int chunk = Math.max(50, batch.size() / Math.max(1, workerThreads));
        List<Future<List<RowResult>>> futures = new ArrayList<>();

        for (int i = 0; i < batch.size(); i += chunk) {
            List<ImportRow> slice = batch.subList(i, Math.min(i + chunk, batch.size()));
            futures.add(pool.submit(() -> processSlice(slice)));
        }

        List<RowResult> results = new ArrayList<>(batch.size());
        for (Future<List<RowResult>> f : futures) {
            try {
                results.addAll(f.get());
            } catch (Exception e) {
                log.warn("Batch slice failed: {}", e.getMessage());
            }
        }

        long s = results.stream().filter(r -> "PASS".equals(r.getStatus())).count();
        long f = results.size() - s;
        success.addAndGet(s);
        failed.addAndGet(f);
        total.addAndGet(results.size());

        synchronized (writeLock) {
            try {
                for (RowResult r : results) {
                    printer.printRecord(r.getRowNumber(), r.getName(), r.getEmail(), r.getStatus(), r.getMessage());
                }
                printer.flush();
            } catch (Exception e) {
                log.warn("Failed writing result rows: {}", e.getMessage());
            }
        }

        // Periodic progress update
        transactionTemplate.executeWithoutResult(status ->
                jobRepository.incrementCounts(jobId, results.size(), s, f));
    }

    private List<RowResult> processSlice(List<ImportRow> rows) {
        return transactionTemplate.execute(status -> {
            List<RowResult> out = new ArrayList<>(rows.size());
            Role defaultRole = roleRepository.findByName("USER")
                    .orElseGet(() -> roleRepository.save(Role.builder().name("USER").description("Default").build()));

            for (ImportRow row : rows) {
                out.add(processOne(row, defaultRole));
            }
            return out;
        });
    }

    private RowResult processOne(ImportRow row, Role defaultRole) {
        String name = row.getName();
        String email = row.getEmail() == null ? null : row.getEmail().trim().toLowerCase(Locale.ROOT);
        String password = row.getPassword();

        if (name == null || name.isBlank()) {
            return fail(row, "Name is required");
        }
        if (email == null || email.isBlank() || !email.contains("@")) {
            return fail(row, "Valid email is required");
        }
        if (password == null || password.length() < 6) {
            return fail(row, "Password must be at least 6 characters");
        }
        if (userRepository.existsByEmail(email)) {
            return fail(row, "Email already registered");
        }

        try {
            Set<Role> roles = resolveRoles(row.getRoles(), defaultRole);
            User user = User.builder()
                    .name(name.trim())
                    .email(email)
                    .passwordHash(passwordEncoder.encode(password))
                    .roles(roles)
                    .build();
            userRepository.save(user);
            return RowResult.builder()
                    .rowNumber(row.getRowNumber())
                    .name(name)
                    .email(email)
                    .status("PASS")
                    .message("Created")
                    .build();
        } catch (Exception e) {
            return fail(row, "Save failed: " + e.getMessage());
        }
    }

    private Set<Role> resolveRoles(String rolesCsv, Role defaultRole) {
        if (rolesCsv == null || rolesCsv.isBlank()) {
            return new HashSet<>(Set.of(defaultRole));
        }
        Set<String> names = Arrays.stream(rolesCsv.split("[,;|]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toUpperCase)
                .collect(Collectors.toSet());
        if (names.isEmpty()) {
            return new HashSet<>(Set.of(defaultRole));
        }
        Set<Role> roles = new HashSet<>();
        for (String n : names) {
            Role r = roleRepository.findByName(n)
                    .orElseGet(() -> roleRepository.save(Role.builder().name(n).description("Auto-created").build()));
            roles.add(r);
        }
        return roles;
    }

    private RowResult fail(ImportRow row, String message) {
        return RowResult.builder()
                .rowNumber(row.getRowNumber())
                .name(row.getName())
                .email(row.getEmail())
                .status("FAIL")
                .message(message)
                .build();
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
