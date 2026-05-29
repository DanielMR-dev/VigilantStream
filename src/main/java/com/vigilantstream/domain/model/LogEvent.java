package com.vigilantstream.domain.model;

import java.time.ZonedDateTime;
import java.util.UUID;

/**
 * Immutable domain record representing a normalized security log event.
 *
 * @param id         unique identifier (auto-generated if null)
 * @param timestamp  event timestamp (defaults to now if null)
 * @param sourceIp   originating IP address (required, non-blank)
 * @param eventType  classified event type (required, non-null)
 * @param username   associated username (optional, may be null)
 * @param rawMessage original raw log message (defaults to empty string if null)
 */
public record LogEvent(
    UUID id,
    ZonedDateTime timestamp,
    String sourceIp,
    LogEventType eventType,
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
        if (eventType == null) {
            throw new IllegalArgumentException("eventType cannot be null");
        }
        if (rawMessage == null) {
            rawMessage = "";
        }
    }
}
