package com.vigilantstream.domain.service;

import com.vigilantstream.domain.model.AlertStatus;
import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.LogEventType;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.model.SecurityAlert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

class CorrelationEngineTest {

    private CorrelationEngine engine;

    @BeforeEach
    void setUp() {
        engine = new CorrelationEngine();
    }

    // ────────────────────────────────────────────────────────────────────────
    //  Existing tests — refactored to use enums
    // ────────────────────────────────────────────────────────────────────────

    @Test
    void testBruteForceSSH_triggersOnSixthEvent() {
        String ip = "192.168.1.50";
        ZonedDateTime now = ZonedDateTime.now();

        // Send 5 SSH_AUTH_FAIL events (should NOT trigger)
        for (int i = 0; i < 5; i++) {
            LogEvent event = new LogEvent(UUID.randomUUID(), now.plusSeconds(i), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed");
            Optional<SecurityAlert> alert = engine.evaluate(event);
            assertFalse(alert.isPresent(), "Should not trigger alert on event " + (i + 1));
        }

        // Send the 6th event (should trigger)
        LogEvent event6 = new LogEvent(UUID.randomUUID(), now.plusSeconds(5), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed");
        Optional<SecurityAlert> alert = engine.evaluate(event6);

        assertTrue(alert.isPresent(), "Should trigger alert on 6th event");
        SecurityAlert securityAlert = alert.get();
        assertEquals("BRUTE_FORCE_SSH", securityAlert.ruleName());
        assertEquals(LogSeverity.HIGH, securityAlert.severity());
        assertEquals(ip, securityAlert.targetIp());
        assertEquals(AlertStatus.OPEN, securityAlert.status());
    }

    @Test
    void testBruteForceSSH_doesNotTrigger_ifSpreadOutOverTenSeconds() {
        String ip = "192.168.1.51";
        ZonedDateTime now = ZonedDateTime.now();

        // Send 6 events spaced by 3 seconds each (total 15 seconds window, so at any point <= 10s there are at most 4 events)
        for (int i = 0; i < 6; i++) {
            LogEvent event = new LogEvent(UUID.randomUUID(), now.plusSeconds(i * 3), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed");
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
            engine.evaluate(new LogEvent(UUID.randomUUID(), now.plusSeconds(i), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed"));
        }
        Optional<SecurityAlert> firstAlert = engine.evaluate(
            new LogEvent(UUID.randomUUID(), now.plusSeconds(5), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed")
        );
        assertTrue(firstAlert.isPresent(), "First alert should trigger");

        // 2. Try to trigger again immediately (should be throttled)
        for (int i = 0; i < 6; i++) {
            Optional<SecurityAlert> throttledAlert = engine.evaluate(
                new LogEvent(UUID.randomUUID(), now.plusSeconds(6 + i), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed")
            );
            assertFalse(throttledAlert.isPresent(), "Subsequent alerts should be suppressed by cooldown");
        }

        // 3. Trigger again AFTER 60 seconds cooldown expires (60 seconds after first trigger at now + 5s is now + 65s)
        ZonedDateTime secondWindowStart = now.plusSeconds(66);
        for (int i = 0; i < 5; i++) {
            engine.evaluate(new LogEvent(UUID.randomUUID(), secondWindowStart.plusSeconds(i), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed"));
        }
        Optional<SecurityAlert> secondAlert = engine.evaluate(
            new LogEvent(UUID.randomUUID(), secondWindowStart.plusSeconds(5), ip, LogEventType.SSH_AUTH_FAIL, "admin", "failed")
        );
        assertTrue(secondAlert.isPresent(), "Second alert should trigger after cooldown expires");
    }

    @Test
    void testSQLInjection_triggersCriticalAlertImmediately() {
        String ip = "192.168.1.53";
        ZonedDateTime now = ZonedDateTime.now();

        LogEvent event = new LogEvent(UUID.randomUUID(), now, ip, LogEventType.SQL_INJECTION, "attacker", "SELECT * FROM users WHERE '1'='1'");
        Optional<SecurityAlert> alert = engine.evaluate(event);

        assertTrue(alert.isPresent(), "Should trigger immediate alert for SQL Injection");
        SecurityAlert securityAlert = alert.get();
        assertEquals("MALICIOUS_PAYLOAD_DETECTED", securityAlert.ruleName());
        assertEquals(LogSeverity.CRITICAL, securityAlert.severity());
        assertEquals(ip, securityAlert.targetIp());
    }

    // ────────────────────────────────────────────────────────────────────────
    //  New tests — LogEventType.fromString()
    // ────────────────────────────────────────────────────────────────────────

    @Test
    void testLogEventType_fromString_validValues() {
        assertEquals(LogEventType.SSH_AUTH_FAIL, LogEventType.fromString("ssh_auth_fail"));
        assertEquals(LogEventType.SQL_INJECTION, LogEventType.fromString("SQL_INJECTION"));
        assertEquals(LogEventType.MALICIOUS, LogEventType.fromString("malicious"));
        assertEquals(LogEventType.AUTH, LogEventType.fromString("AUTH"));
        assertEquals(LogEventType.WEB, LogEventType.fromString("web"));
        assertEquals(LogEventType.UNKNOWN, LogEventType.fromString("UNKNOWN"));
    }

    @Test
    void testLogEventType_fromString_nullReturnsUnknown() {
        assertEquals(LogEventType.UNKNOWN, LogEventType.fromString(null));
    }

    @Test
    void testLogEventType_fromString_unrecognizedReturnsUnknown() {
        assertEquals(LogEventType.UNKNOWN, LogEventType.fromString("QUALYS_SCAN"));
        assertEquals(LogEventType.UNKNOWN, LogEventType.fromString("SOME_RANDOM_TYPE"));
    }

    @Test
    void testLogEventType_fromString_blankReturnsUnknown() {
        assertEquals(LogEventType.UNKNOWN, LogEventType.fromString(""));
        assertEquals(LogEventType.UNKNOWN, LogEventType.fromString("   "));
    }

    @Test
    void testLogEventType_fromString_trimAndCaseInsensitive() {
        assertEquals(LogEventType.SQL_INJECTION, LogEventType.fromString("  Sql_Injection  "));
        assertEquals(LogEventType.SSH_AUTH_FAIL, LogEventType.fromString("\tssh_auth_fail\n"));
    }

    // ────────────────────────────────────────────────────────────────────────
    //  Concurrency test — Virtual Threads + atomic cooldown
    // ────────────────────────────────────────────────────────────────────────

    @Test
    void testBruteForceSSH_concurrentEvents_onlyOneAlert() throws InterruptedException {
        String ip = "10.0.0.99";
        ZonedDateTime baseTime = ZonedDateTime.now();
        int threadCount = 100;

        // Pre-fill 5 events so the very next one triggers the rule
        for (int i = 0; i < 5; i++) {
            engine.evaluate(new LogEvent(
                UUID.randomUUID(), baseTime.plus(Duration.ofMillis(i)), ip,
                LogEventType.SSH_AUTH_FAIL, "root", "failed attempt"
            ));
        }

        ConcurrentLinkedQueue<SecurityAlert> generatedAlerts = new ConcurrentLinkedQueue<>();
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            Thread.ofVirtual().name("vt-ssh-" + i).start(() -> {
                try {
                    startGate.await(); // All threads start simultaneously
                    Optional<SecurityAlert> result = engine.evaluate(new LogEvent(
                        UUID.randomUUID(), baseTime.plus(Duration.ofMillis(5 + index)), ip,
                        LogEventType.SSH_AUTH_FAIL, "root", "failed attempt"
                    ));
                    result.ifPresent(generatedAlerts::add);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startGate.countDown(); // Release all virtual threads at once
        doneLatch.await();

        assertEquals(1, generatedAlerts.size(),
            "Exactly 1 alert should be produced despite 100 concurrent triggering events");
        SecurityAlert alert = generatedAlerts.peek();
        assertNotNull(alert);
        assertEquals("BRUTE_FORCE_SSH", alert.ruleName());
        assertEquals(LogSeverity.HIGH, alert.severity());
        assertEquals(AlertStatus.OPEN, alert.status());
    }
}
