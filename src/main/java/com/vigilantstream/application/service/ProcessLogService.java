package com.vigilantstream.application.service;

import com.vigilantstream.domain.model.AlertStatus;
import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.model.SecurityAlert;
import com.vigilantstream.domain.ports.in.ProcessLogUseCase;
import com.vigilantstream.domain.ports.out.AlertRepositoryPort;
import com.vigilantstream.domain.ports.out.EventPublisherPort;
import com.vigilantstream.domain.ports.out.EventRepositoryPort;
import com.vigilantstream.domain.ports.out.NotificationPort;
import com.vigilantstream.domain.service.CorrelationEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.Optional;

/**
 * Application service that orchestrates the log processing pipeline:
 * <ol>
 *   <li>Persist the normalized log event</li>
 *   <li>Evaluate correlation rules</li>
 *   <li>Persist any generated security alert</li>
 *   <li>Publish the alert to the event broker</li>
 *   <li>Dispatch a webhook notification for HIGH/CRITICAL OPEN alerts</li>
 * </ol>
 * <p>
 * The pipeline is split into two phases to avoid holding a JDBC connection
 * during external I/O (Kafka publish + HTTP webhook). The transactional
 * phase (steps 1-3) uses {@link TransactionTemplate} programmatically so that
 * the connection is released as soon as the DB writes complete.
 */
@Service
public class ProcessLogService implements ProcessLogUseCase {

    private static final Logger log = LoggerFactory.getLogger(ProcessLogService.class);

    private final CorrelationEngine correlationEngine;
    private final EventRepositoryPort eventRepositoryPort;
    private final AlertRepositoryPort alertRepositoryPort;
    private final EventPublisherPort eventPublisherPort;
    private final NotificationPort notificationPort;
    private final TransactionTemplate transactionTemplate;

    public ProcessLogService(CorrelationEngine correlationEngine,
                              EventRepositoryPort eventRepositoryPort,
                              AlertRepositoryPort alertRepositoryPort,
                              EventPublisherPort eventPublisherPort,
                              NotificationPort notificationPort,
                              PlatformTransactionManager transactionManager) {
        this.correlationEngine = Objects.requireNonNull(correlationEngine);
        this.eventRepositoryPort = Objects.requireNonNull(eventRepositoryPort);
        this.alertRepositoryPort = Objects.requireNonNull(alertRepositoryPort);
        this.eventPublisherPort = Objects.requireNonNull(eventPublisherPort);
        this.notificationPort = Objects.requireNonNull(notificationPort);
        this.transactionTemplate = new TransactionTemplate(Objects.requireNonNull(transactionManager));
    }

    @Override
    public void process(LogEvent event) {
        log.debug("Processing log event: {}", event.id());

        // Phase 1: Transactional (DB writes only — connection released after commit)
        Optional<SecurityAlert> savedAlert = executeTransactionalPhase(event);

        // Phase 2: Post-transactional (external I/O — no DB connection held)
        savedAlert.ifPresent(this::executePostTransactionalPhase);
    }

    /**
     * Phase 1: Persists the log event, evaluates correlation rules, and persists
     * any triggered alert — all within a single database transaction.
     * The JDBC connection is released as soon as this method returns.
     */
    private Optional<SecurityAlert> executeTransactionalPhase(LogEvent event) {
        return transactionTemplate.execute(status -> {
            // Step 1: Persist the normalized event
            eventRepositoryPort.save(event);

            // Step 2: Evaluate correlation rules (in-memory, fast)
            Optional<SecurityAlert> potentialAlert = correlationEngine.evaluate(event);

            // Step 3: Persist alert if triggered
            return potentialAlert.map(alert -> {
                log.warn("Security alert triggered: {} [{}] for IP: {}",
                         alert.ruleName(), alert.severity(), alert.targetIp());
                return alertRepositoryPort.save(alert);
            });
        });
    }

    /**
     * Phase 2: Publishes the alert to Kafka and dispatches webhook notifications.
     * Runs AFTER the DB transaction commits — no JDBC connection is held.
     */
    private void executePostTransactionalPhase(SecurityAlert alert) {
        // Step 4: Publish alert to Kafka
        try {
            eventPublisherPort.publishAlert(alert);
        } catch (Exception e) {
            log.error("Failed to publish security alert to messaging broker", e);
        }

        // Step 5: Dispatch webhook for HIGH/CRITICAL OPEN alerts
        boolean isHighOrCritical = alert.severity() == LogSeverity.HIGH
                                 || alert.severity() == LogSeverity.CRITICAL;
        boolean isOpen = alert.status() == AlertStatus.OPEN;

        if (isOpen && isHighOrCritical) {
            try {
                notificationPort.sendCriticalNotification(alert);
            } catch (Exception e) {
                log.error("Failed to dispatch webhook alert notification", e);
            }
        }
    }
}
