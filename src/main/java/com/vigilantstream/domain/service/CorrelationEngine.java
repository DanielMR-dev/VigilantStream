package com.vigilantstream.domain.service;

import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.SecurityAlert;

import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class CorrelationEngine {

    // Tracks timestamps of SSH_AUTH_FAIL events per source IP
    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<ZonedDateTime>> sshAuthFailTimes = new ConcurrentHashMap<>();

    // Tracks cooldowns per target IP and rule name
    private final ConcurrentHashMap<String, ZonedDateTime> alertCooldowns = new ConcurrentHashMap<>();

    /**
     * Evaluates a LogEvent against security rules.
     * Returns an Optional SecurityAlert if a rule triggers and is not throttled.
     */
    public Optional<SecurityAlert> evaluate(LogEvent event) {
        String sourceIp = event.sourceIp();
        ZonedDateTime eventTime = event.timestamp();

        // Rule 1: BRUTE_FORCE_SSH (Temporal correlation)
        if ("SSH_AUTH_FAIL".equalsIgnoreCase(event.eventType())) {
            boolean triggerBruteForce = false;

            // Atomically add, prune, and check window size
            ConcurrentLinkedQueue<ZonedDateTime> times = sshAuthFailTimes.compute(sourceIp, (ip, list) -> {
                if (list == null) {
                    list = new ConcurrentLinkedQueue<>();
                }
                list.add(eventTime);
                ZonedDateTime limit = eventTime.minusSeconds(10);
                while (!list.isEmpty() && list.peek().isBefore(limit)) {
                    list.poll();
                }
                return list;
            });

            // "más de 5 eventos" means strictly > 5 events
            if (times != null && times.size() > 5) {
                triggerBruteForce = true;
            }

            if (triggerBruteForce) {
                String ruleName = "BRUTE_FORCE_SSH";
                String cooldownKey = sourceIp + ":" + ruleName;

                if (isCooldownActive(cooldownKey, eventTime)) {
                    return Optional.empty(); // Throttled
                }

                // Activate cooldown for 60 seconds
                alertCooldowns.put(cooldownKey, eventTime.plusSeconds(60));

                return Optional.of(new SecurityAlert(
                    UUID.randomUUID(),
                    ruleName,
                    "HIGH",
                    sourceIp,
                    "Brute force SSH attack detected from IP " + sourceIp + " (more than 5 SSH_AUTH_FAIL events in 10s)",
                    eventTime,
                    "OPEN"
                ));
            }
        }

        // Rule 2: SQL_INJECTION or generic malicious patterns (Direct trigger)
        if ("SQL_INJECTION".equalsIgnoreCase(event.eventType()) || "MALICIOUS".equalsIgnoreCase(event.eventType())) {
            String ruleName = "MALICIOUS_PAYLOAD_DETECTED";
            String cooldownKey = sourceIp + ":" + ruleName;

            if (isCooldownActive(cooldownKey, eventTime)) {
                return Optional.empty(); // Throttled
            }

            alertCooldowns.put(cooldownKey, eventTime.plusSeconds(60));

            return Optional.of(new SecurityAlert(
                UUID.randomUUID(),
                ruleName,
                "CRITICAL",
                sourceIp,
                "Malicious or SQL Injection attempt detected from IP " + sourceIp + ": " + event.rawMessage(),
                eventTime,
                "OPEN"
            ));
        }

        return Optional.empty();
    }

    private boolean isCooldownActive(String cooldownKey, ZonedDateTime currentTime) {
        ZonedDateTime cooldownUntil = alertCooldowns.get(cooldownKey);
        return cooldownUntil != null && currentTime.isBefore(cooldownUntil);
    }

    /**
     * Helper to clear caches, useful for testing.
     */
    public void clearState() {
        sshAuthFailTimes.clear();
        alertCooldowns.clear();
    }
}
