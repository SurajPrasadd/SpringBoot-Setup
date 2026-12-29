package com.sitarabeads.backend.repository;

import com.sitarabeads.backend.entity.BasicAuthClient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BasicAuthClientRepository extends JpaRepository<BasicAuthClient, Integer> {

    List<BasicAuthClient> findByClientId(String clientId);

    Optional<BasicAuthClient> findFirstByClientId(String clientId);

    boolean existsByClientId(String clientId);
}
