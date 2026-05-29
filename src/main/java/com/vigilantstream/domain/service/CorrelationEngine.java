package com.vigilantstream.domain.service;

import com.vigilantstream.domain.model.AlertStatus;
import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.LogEventType;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.model.SecurityAlert;

import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Pure domain service that evaluates incoming {@link LogEvent}s against correlation rules
 * and produces {@link SecurityAlert}s when conditions are met.
 *
 * <p>This class is framework-free (no Spring annotations). It is instantiated in an
 * infrastructure {@code @Configuration} class and injected via constructor.</p>
 *
 * <h2>Rules</h2>
 * <ul>
 *   <li><b>BRUTE_FORCE_SSH</b>: triggers when more than 5 {@code SSH_AUTH_FAIL} events
 *       from the same source IP occur within a 10-second sliding window.</li>
 *   <li><b>MALICIOUS_PAYLOAD_DETECTED</b>: triggers immediately on {@code SQL_INJECTION}
 *       or {@code MALICIOUS} event types.</li>
 * </ul>
 *
 * <h2>Throttling</h2>
 * <p>Each rule+IP combination has a 60-second cooldown to prevent alert flooding.
 * Cooldown activation uses {@link ConcurrentHashMap#compute} for atomic, lock-free updates
 * that are safe under Virtual Threads (no {@code synchronized} blocks).</p>
 */
public class CorrelationEngine {

    // Tracks timestamps of SSH_AUTH_FAIL events per source IP
    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<ZonedDateTime>> sshAuthFailTimes = new ConcurrentHashMap<>();

    // Tracks cooldowns per target IP and rule name
    private final ConcurrentHashMap<String, ZonedDateTime> alertCooldowns = new ConcurrentHashMap<>();

    /**
     * Evaluates a {@link LogEvent} against security correlation rules.
     *
     * @param event the incoming log event to evaluate
     * @return an {@link Optional} containing a {@link SecurityAlert} if a rule triggers
     *         and is not throttled by cooldown; otherwise {@link Optional#empty()}
     */
    public Optional<SecurityAlert> evaluate(LogEvent event) {
        String sourceIp = event.sourceIp();
        ZonedDateTime eventTime = event.timestamp();

        return switch (event.eventType()) {
            case SSH_AUTH_FAIL -> evaluateBruteForceSSH(sourceIp, eventTime, event);
            case SQL_INJECTION, MALICIOUS -> evaluateMaliciousPayload(sourceIp, eventTime, event);
            case AUTH, WEB, UNKNOWN -> Optional.empty();
        };
    }

    /**
     * Rule 1: BRUTE_FORCE_SSH — Temporal correlation.
     * Triggers when more than 5 SSH_AUTH_FAIL events from the same IP occur within 10 seconds.
     */
    private Optional<SecurityAlert> evaluateBruteForceSSH(String sourceIp, ZonedDateTime eventTime, LogEvent event) {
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
        if (times == null || times.size() <= 5) {
            return Optional.empty();
        }

        String ruleName = "BRUTE_FORCE_SSH";
        String cooldownKey = sourceIp + ":" + ruleName;

        if (!tryActivateCooldown(cooldownKey, eventTime, 60)) {
            return Optional.empty(); // Throttled
        }

        return Optional.of(new SecurityAlert(
            UUID.randomUUID(),
            ruleName,
            LogSeverity.HIGH,
            sourceIp,
            "Brute force SSH attack detected from IP " + sourceIp + " (more than 5 SSH_AUTH_FAIL events in 10s)",
            eventTime,
            AlertStatus.OPEN
        ));
    }

    /**
     * Rule 2: MALICIOUS_PAYLOAD_DETECTED — Direct trigger.
     * Fires immediately on SQL_INJECTION or MALICIOUS event types.
     */
    private Optional<SecurityAlert> evaluateMaliciousPayload(String sourceIp, ZonedDateTime eventTime, LogEvent event) {
        String ruleName = "MALICIOUS_PAYLOAD_DETECTED";
        String cooldownKey = sourceIp + ":" + ruleName;

        if (!tryActivateCooldown(cooldownKey, eventTime, 60)) {
            return Optional.empty(); // Throttled
        }

        return Optional.of(new SecurityAlert(
            UUID.randomUUID(),
            ruleName,
            LogSeverity.CRITICAL,
            sourceIp,
            "Malicious or SQL Injection attempt detected from IP " + sourceIp + ": " + event.rawMessage(),
            eventTime,
            AlertStatus.OPEN
        ));
    }

    /**
     * Atomically attempts to activate or renew a cooldown for the given key.
     *
     * <p>Uses {@link ConcurrentHashMap#compute} to ensure atomicity without {@code synchronized}
     * blocks, making it safe for Virtual Threads (no carrier thread pinning).</p>
     *
     * <p>The lambda performs only in-memory computation (no I/O).</p>
     *
     * @param cooldownKey     unique key identifying the rule+IP combination
     * @param eventTime       the timestamp of the current event
     * @param cooldownSeconds the cooldown duration in seconds
     * @return {@code true} if the cooldown was activated (alert should proceed);
     *         {@code false} if the cooldown is still active (alert should be suppressed)
     */
    private boolean tryActivateCooldown(String cooldownKey, ZonedDateTime eventTime, long cooldownSeconds) {
        boolean[] activated = {false};
        alertCooldowns.compute(cooldownKey, (key, existingUntil) -> {
            if (existingUntil == null || !eventTime.isBefore(existingUntil)) {
                activated[0] = true;
                return eventTime.plusSeconds(cooldownSeconds);
            }
            activated[0] = false;
            return existingUntil;
        });
        return activated[0];
    }

    /**
     * Clears all internal state (SSH failure windows and cooldowns).
     * Useful for testing to ensure a clean slate between test cases.
     */
    public void clearState() {
        sshAuthFailTimes.clear();
        alertCooldowns.clear();
    }
}
