package com.vigilantstream.infrastructure.adapters.out.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vigilantstream.domain.model.SecurityAlert;
import com.vigilantstream.domain.ports.out.EventPublisherPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaEventPublisherAdapter implements EventPublisherPort {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisherAdapter.class);
    
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String alertTopic;

    public KafkaEventPublisherAdapter(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.topics.security-alerts:security-alerts}") String alertTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.alertTopic = alertTopic;
    }

    @Override
    public void publishAlert(SecurityAlert alert) {
        try {
            String jsonPayload = objectMapper.writeValueAsString(alert);
            String key = alert.id().toString();
            
            log.info("Publishing alert to Kafka topic '{}' with key: {}", alertTopic, key);
            
            kafkaTemplate.send(alertTopic, key, jsonPayload)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to asynchronously publish alert ID: {} to topic {}", alert.id(), alertTopic, ex);
                    } else {
                        log.debug("Successfully published alert ID: {} to topic {} partition {} offset {}", 
                                  alert.id(), alertTopic, result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                    }
                });
        } catch (Exception e) {
            log.error("Failed to serialize SecurityAlert record to JSON: {}", alert, e);
            throw new RuntimeException("Serialization failure during alert dispatch", e);
        }
    }
}
