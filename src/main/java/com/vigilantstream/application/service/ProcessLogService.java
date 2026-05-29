package com.vigilantstream.application.service;

import com.vigilantstream.domain.model.LogEvent;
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
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

@Service
public class ProcessLogService implements ProcessLogUseCase {

    private static final Logger log = LoggerFactory.getLogger(ProcessLogService.class);

    private final CorrelationEngine correlationEngine;
    private final EventRepositoryPort eventRepositoryPort;
    private final AlertRepositoryPort alertRepositoryPort;
    private final EventPublisherPort eventPublisherPort;
    private final NotificationPort notificationPort;

    public ProcessLogService(CorrelationEngine correlationEngine,
                              EventRepositoryPort eventRepositoryPort,
                              AlertRepositoryPort alertRepositoryPort,
                              EventPublisherPort eventPublisherPort,
                              NotificationPort notificationPort) {
        this.correlationEngine = Objects.requireNonNull(correlationEngine);
        this.eventRepositoryPort = Objects.requireNonNull(eventRepositoryPort);
        this.alertRepositoryPort = Objects.requireNonNull(alertRepositoryPort);
        this.eventPublisherPort = Objects.requireNonNull(eventPublisherPort);
        this.notificationPort = Objects.requireNonNull(notificationPort);
    }

    @Override
    @Transactional
    public void process(LogEvent event) {
        log.debug("Processing and persisting log event: {}", event.id());
        
        // 1. Persist the normalized event to database
        eventRepositoryPort.save(event);
        
        // 2. Evaluate rules
        Optional<SecurityAlert> potentialAlert = correlationEngine.evaluate(event);
        
        if (potentialAlert.isPresent()) {
            SecurityAlert alert = potentialAlert.get();
            log.warn("Security alert triggered: {} [{}] for IP: {}", alert.ruleName(), alert.severity(), alert.targetIp());
            
            // 3. Persist alert to database
            SecurityAlert savedAlert = alertRepositoryPort.save(alert);
            
            // 4. Publish alert to Kafka (for other microservices)
            try {
                eventPublisherPort.publishAlert(savedAlert);
            } catch (Exception e) {
                log.error("Failed to publish security alert to messaging broker", e);
            }
            
            // 5. Dispatch Webhook for OPEN alerts with severity HIGH or CRITICAL
            boolean isHighOrCritical = "HIGH".equalsIgnoreCase(savedAlert.severity()) || "CRITICAL".equalsIgnoreCase(savedAlert.severity());
            boolean isOpen = "OPEN".equalsIgnoreCase(savedAlert.status());
            
            if (isOpen && isHighOrCritical) {
                try {
                    notificationPort.sendCriticalNotification(savedAlert);
                } catch (Exception e) {
                    log.error("Failed to dispatch webhook alert notification", e);
                }
            }
        }
    }
}
