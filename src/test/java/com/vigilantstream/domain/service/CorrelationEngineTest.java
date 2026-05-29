package com.vigilantstream.domain.service;

import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.SecurityAlert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CorrelationEngineTest {

    private CorrelationEngine engine;

    @BeforeEach
    void setUp() {
        engine = new CorrelationEngine();
    }

    @Test
    void testBruteForceSSH_triggersOnSixthEvent() {
        String ip = "192.168.1.50";
        ZonedDateTime now = ZonedDateTime.now();

        // Send 5 SSH_AUTH_FAIL events (should NOT trigger)
        for (int i = 0; i < 5; i++) {
            LogEvent event = new LogEvent(UUID.randomUUID(), now.plusSeconds(i), ip, "SSH_AUTH_FAIL", "admin", "failed");
            Optional<SecurityAlert> alert = engine.evaluate(event);
            assertFalse(alert.isPresent(), "Should not trigger alert on event " + (i + 1));
        }

        // Send the 6th event (should trigger)
        LogEvent event6 = new LogEvent(UUID.randomUUID(), now.plusSeconds(5), ip, "SSH_AUTH_FAIL", "admin", "failed");
        Optional<SecurityAlert> alert = engine.evaluate(event6);

        assertTrue(alert.isPresent(), "Should trigger alert on 6th event");
        SecurityAlert securityAlert = alert.get();
        assertEquals("BRUTE_FORCE_SSH", securityAlert.ruleName());
        assertEquals("HIGH", securityAlert.severity());
        assertEquals(ip, securityAlert.targetIp());
        assertEquals("OPEN", securityAlert.status());
    }

    @Test
    void testBruteForceSSH_doesNotTrigger_ifSpreadOutOverTenSeconds() {
        String ip = "192.168.1.51";
        ZonedDateTime now = ZonedDateTime.now();

        // Send 5 events spaced by 3 seconds each (total 12 seconds window, so at any point <= 10s there are at most 4 events)
        for (int i = 0; i < 6; i++) {
            LogEvent event = new LogEvent(UUID.randomUUID(), now.plusSeconds(i * 3), ip, "SSH_AUTH_FAIL", "admin", "failed");
            Optional<SecurityAlert> alert = engine.evaluate(event);
            assertFalse(alert.isPresent(), "Should not trigger alert when events are spread out");
        }
    }

    @Test
    void testThrottling_preventsDuplicateAlertsWithinCooldown() {
        String ip = "192.168.1.52";
        ZonedDateTime now = ZonedDateTime.now();

        // 1. Trigger the brute force alert
        for (int i = 0; i < 5; i++) {
            engine.evaluate(new LogEvent(UUID.randomUUID(), now.plusSeconds(i), ip, "SSH_AUTH_FAIL", "admin", "failed"));
        }
        Optional<SecurityAlert> firstAlert = engine.evaluate(
            new LogEvent(UUID.randomUUID(), now.plusSeconds(5), ip, "SSH_AUTH_FAIL", "admin", "failed")
        );
        assertTrue(firstAlert.isPresent(), "First alert should trigger");

        // 2. Try to trigger again immediately (should be throttled)
        for (int i = 0; i < 6; i++) {
            Optional<SecurityAlert> throttledAlert = engine.evaluate(
                new LogEvent(UUID.randomUUID(), now.plusSeconds(6 + i), ip, "SSH_AUTH_FAIL", "admin", "failed")
            );
            assertFalse(throttledAlert.isPresent(), "Subsequent alerts should be suppressed by cooldown");
        }

        // 3. Trigger again AFTER 60 seconds cooldown expires (60 seconds after first trigger at now + 5s is now + 65s)
        // Let's send 5 failures inside the next window starting at now + 66s
        ZonedDateTime secondWindowStart = now.plusSeconds(66);
        for (int i = 0; i < 5; i++) {
            engine.evaluate(new LogEvent(UUID.randomUUID(), secondWindowStart.plusSeconds(i), ip, "SSH_AUTH_FAIL", "admin", "failed"));
        }
        Optional<SecurityAlert> secondAlert = engine.evaluate(
            new LogEvent(UUID.randomUUID(), secondWindowStart.plusSeconds(5), ip, "SSH_AUTH_FAIL", "admin", "failed")
        );
        assertTrue(secondAlert.isPresent(), "Second alert should trigger after cooldown expires");
    }

    @Test
    void testSQLInjection_triggersCriticalAlertImmediately() {
        String ip = "192.168.1.53";
        ZonedDateTime now = ZonedDateTime.now();

        LogEvent event = new LogEvent(UUID.randomUUID(), now, ip, "SQL_INJECTION", "attacker", "SELECT * FROM users WHERE '1'='1'");
        Optional<SecurityAlert> alert = engine.evaluate(event);

        assertTrue(alert.isPresent(), "Should trigger immediate alert for SQL Injection");
        SecurityAlert securityAlert = alert.get();
        assertEquals("MALICIOUS_PAYLOAD_DETECTED", securityAlert.ruleName());
        assertEquals("CRITICAL", securityAlert.severity());
        assertEquals(ip, securityAlert.targetIp());
    }
}
