package com.vigilantstream.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record LogEvent(
    UUID id,
    Instant timestamp,
    String source,
    String logType,
    LogSeverity severity,
    Map<String, Object> payload,
    Map<String, String> metadata
) {
    public LogEvent {
        if (id == null) id = UUID.randomUUID();
        if (timestamp == null) timestamp = Instant.now();
        if (source == null || source.isBlank()) throw new IllegalArgumentException("Source cannot be empty");
        if (logType == null || logType.isBlank()) throw new IllegalArgumentException("LogType cannot be empty");
        if (severity == null) severity = LogSeverity.INFO;
        payload = payload != null ? Map.copyOf(payload) : Map.of();
        metadata = metadata != null ? Map.copyOf(metadata) : Map.of();
    }
}
