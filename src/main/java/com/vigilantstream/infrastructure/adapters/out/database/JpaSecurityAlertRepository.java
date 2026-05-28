package com.vigilantstream.infrastructure.adapters.out.database;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface JpaSecurityAlertRepository extends JpaRepository<SecurityAlertEntity, UUID> {
}
