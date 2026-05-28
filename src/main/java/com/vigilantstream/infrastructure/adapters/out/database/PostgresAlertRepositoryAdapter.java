package com.vigilantstream.infrastructure.adapters.out.database;

import com.vigilantstream.domain.model.SecurityAlert;
import com.vigilantstream.domain.ports.out.AlertRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class PostgresAlertRepositoryAdapter implements AlertRepositoryPort {

    private final JpaSecurityAlertRepository jpaRepository;

    public PostgresAlertRepositoryAdapter(JpaSecurityAlertRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public SecurityAlert save(SecurityAlert alert) {
        SecurityAlertEntity entity = SecurityAlertEntity.fromDomain(alert);
        SecurityAlertEntity savedEntity = jpaRepository.save(entity);
        return savedEntity.toDomain();
    }

    @Override
    public Optional<SecurityAlert> findById(UUID id) {
        return jpaRepository.findById(id).map(SecurityAlertEntity::toDomain);
    }
}
