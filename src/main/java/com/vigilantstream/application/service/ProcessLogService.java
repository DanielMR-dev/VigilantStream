package com.vigilantstream.application.service;

import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.model.SecurityAlert;
import com.vigilantstream.domain.ports.in.ProcessLogUseCase;
import com.vigilantstream.domain.ports.out.AlertRepositoryPort;
import com.vigilantstream.domain.ports.out.EventPublisherPort;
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
    private final AlertRepositoryPort alertRepositoryPort;
    private final EventPublisherPort eventPublisherPort;
    private final NotificationPort notificationPort;

    public ProcessLogService(CorrelationEngine correlationEngine,
                              AlertRepositoryPort alertRepositoryPort,
                              EventPublisherPort eventPublisherPort,
                              NotificationPort notificationPort) {
        this.correlationEngine = Objects.requireNonNull(correlationEngine);
        this.alertRepositoryPort = Objects.requireNonNull(alertRepositoryPort);
        this.eventPublisherPort = Objects.requireNonNull(eventPublisherPort);
        this.notificationPort = Objects.requireNonNull(notificationPort);
    }

    @Override
    @Transactional
    public void process(LogEvent event) {
        log.debug("Processing log event: {}", event.id());
        
        Optional<SecurityAlert> potentialAlert = correlationEngine.evaluate(event);
        
        if (potentialAlert.isPresent()) {
            SecurityAlert alert = potentialAlert.get();
            log.warn("Security alert triggered: {} [{}]", alert.ruleName(), alert.severity());
            
            // 1. Persist to database
            SecurityAlert savedAlert = alertRepositoryPort.save(alert);
            
            // 2. Publish alert to Kafka (for other microservices)
            try {
                eventPublisherPort.publishAlert(savedAlert);
            } catch (Exception e) {
                log.error("Failed to publish security alert to messaging broker", e);
            }
            
            // 3. Dispatch Webhook for CRITICAL incidents
            if (savedAlert.severity() == LogSeverity.CRITICAL) {
                try {
                    notificationPort.sendCriticalNotification(savedAlert);
                } catch (Exception e) {
                    log.error("Failed to dispatch critical webhook alert notification", e);
                }
            }
        }
    }
}
