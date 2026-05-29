package com.vigilantstream.domain.model;

import java.time.ZonedDateTime;
import java.util.UUID;

public record SecurityAlert(
    UUID id,
    String ruleName,
    String severity, // LOW, MEDIUM, HIGH, CRITICAL
    String targetIp,
    String description,
    ZonedDateTime createdAt,
    String status // OPEN, INVESTIGATING, CLOSED
) {
    public SecurityAlert {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = ZonedDateTime.now();
        }
        if (ruleName == null || ruleName.isBlank()) {
            throw new IllegalArgumentException("ruleName cannot be empty");
        }
        if (severity == null || severity.isBlank()) {
            throw new IllegalArgumentException("severity cannot be empty");
        }
        if (targetIp == null || targetIp.isBlank()) {
            throw new IllegalArgumentException("targetIp cannot be empty");
        }
        if (status == null || status.isBlank()) {
            status = "OPEN";
        }
    }
}
