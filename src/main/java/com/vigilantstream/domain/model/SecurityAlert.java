package com.vigilantstream.domain.model;

import java.time.Instant;
import java.util.UUID;

public record SecurityAlert(
    UUID id,
    UUID logEventId,
    Instant timestamp,
    String ruleId,
    String ruleName,
    LogSeverity severity,
    String description,
    AlertStatus status
) {
    public SecurityAlert {
        if (id == null) id = UUID.randomUUID();
        if (logEventId == null) throw new IllegalArgumentException("LogEvent ID reference is required");
        if (timestamp == null) timestamp = Instant.now();
        if (ruleId == null || ruleId.isBlank()) throw new IllegalArgumentException("Rule ID is required");
        if (ruleName == null || ruleName.isBlank()) throw new IllegalArgumentException("Rule Name is required");
        if (severity == null) severity = LogSeverity.LOW;
        if (status == null) status = AlertStatus.NEW;
    }
}
