package com.vigilantstream.domain.service;

import com.vigilantstream.domain.model.AlertStatus;
import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.model.SecurityAlert;

import java.util.Optional;
import java.util.UUID;

public class CorrelationEngine {

    /**
     * Evaluates a LogEvent against security rules.
     * Returns an Optional SecurityAlert if a rule triggers.
     */
    public Optional<SecurityAlert> evaluate(LogEvent event) {
        // Rule 1: High/Critical severity events immediately trigger security alerts
        if (event.severity() == LogSeverity.HIGH || event.severity() == LogSeverity.CRITICAL) {
            return Optional.of(new SecurityAlert(
                UUID.randomUUID(),
                event.id(),
                event.timestamp(),
                "RULE-001",
                "High Severity Log Event Detected",
                event.severity(),
                "Log event with severity " + event.severity() + " ingested from source: " + event.source(),
                AlertStatus.NEW
            ));
        }

        // Rule 2: Brute force login detection
        if ("AUTH".equalsIgnoreCase(event.logType()) && event.payload().containsKey("failed_attempts")) {
            try {
                Number attempts = (Number) event.payload().get("failed_attempts");
                if (attempts != null && attempts.intValue() >= 5) {
                    return Optional.of(new SecurityAlert(
                        UUID.randomUUID(),
                        event.id(),
                        event.timestamp(),
                        "RULE-002",
                        "Brute Force Attempt Detected",
                        LogSeverity.HIGH,
                        "Multiple failed authentication attempts (" + attempts + ") from source: " + event.source(),
                        AlertStatus.NEW
                    ));
                }
            } catch (ClassCastException e) {
                // Ignore parsing errors during business logic evaluation
            }
        }

        // Rule 3: Malicious payload detection
        if (event.payload().containsKey("malicious_activity") && Boolean.TRUE.equals(event.payload().get("malicious_activity"))) {
            return Optional.of(new SecurityAlert(
                UUID.randomUUID(),
                event.id(),
                event.timestamp(),
                "RULE-003",
                "Malicious Pattern Detected",
                LogSeverity.CRITICAL,
                "Explicit malicious activity flag detected on source: " + event.source(),
                AlertStatus.NEW
            ));
        }

        return Optional.empty();
    }
}
