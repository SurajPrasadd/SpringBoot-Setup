package com.sitarabeads.backend.repository;

import com.sitarabeads.backend.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public interface UserRepository extends JpaRepository<User, Integer> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("""
            SELECT DISTINCT u FROM User u
            LEFT JOIN u.roles r
            WHERE (:search IS NULL OR :search = '' OR
                   LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(r.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<User> findAllWithSearch(@Param("search") String search, Pageable pageable);

    @Query("select u.email from User u where u.email in :emails")
    Set<String> findExistingEmails(@Param("emails") Collection<String> emails);
}
