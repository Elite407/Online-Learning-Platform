package com.olp.repository;

import com.olp.entity.IntegrationConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IntegrationConfigRepository extends JpaRepository<IntegrationConfig, Integer> {

    Optional<IntegrationConfig> findByIntegrationType(String integrationType);
}
