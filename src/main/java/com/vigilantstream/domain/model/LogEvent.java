package com.vigilantstream.domain.model;

import java.time.ZonedDateTime;
import java.util.UUID;

public record LogEvent(
    UUID id,
    ZonedDateTime timestamp,
    String sourceIp,
    String eventType,
    String username,
    String rawMessage
) {
    public LogEvent {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (timestamp == null) {
            timestamp = ZonedDateTime.now();
        }
        if (sourceIp == null || sourceIp.isBlank()) {
            throw new IllegalArgumentException("sourceIp cannot be empty");
        }
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("eventType cannot be empty");
        }
        if (rawMessage == null) {
            rawMessage = "";
        }
    }
}
