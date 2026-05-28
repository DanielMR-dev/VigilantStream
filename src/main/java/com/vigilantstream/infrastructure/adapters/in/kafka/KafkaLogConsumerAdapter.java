package com.vigilantstream.infrastructure.adapters.in.kafka;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.ports.in.ProcessLogUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Component
public class KafkaLogConsumerAdapter {

    private static final Logger log = LoggerFactory.getLogger(KafkaLogConsumerAdapter.class);
    private final ProcessLogUseCase processLogUseCase;
    private final ObjectMapper objectMapper;

    public KafkaLogConsumerAdapter(ProcessLogUseCase processLogUseCase, ObjectMapper objectMapper) {
        this.processLogUseCase = processLogUseCase;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
        topics = "${app.topics.raw-logs:raw-logs}",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        log.info("Received raw log on partition {} offset {} with key: {}", 
                 record.partition(), record.offset(), record.key());
        
        try {
            // Parse JSON payload
            Map<String, Object> rawMap = objectMapper.readValue(record.value(), new TypeReference<>() {});
            
            // Map JSON attributes to LogEvent record (normalization)
            LogEvent event = mapToLogEvent(rawMap);
            
            // Execute business use case
            processLogUseCase.process(event);
            
            // Commit offset manually after successful processing
            acknowledgment.acknowledge();
            
        } catch (Exception e) {
            log.error("Failed to process message from raw-logs topic. Raw message: {}", record.value(), e);
            // In a production system, we would publish to a Dead Letter Queue (DLQ) here 
            // or perform structured error recovery before committing/rejecting.
            acknowledgment.acknowledge(); // Acknowledge to prevent blocking the partition loop
        }
    }

    @SuppressWarnings("unchecked")
    private LogEvent mapToLogEvent(Map<String, Object> rawMap) {
        UUID id = rawMap.containsKey("id") 
            ? UUID.fromString(rawMap.get("id").toString()) 
            : UUID.randomUUID();
            
        Instant timestamp = rawMap.containsKey("timestamp") 
            ? Instant.parse(rawMap.get("timestamp").toString()) 
            : Instant.now();
            
        String source = rawMap.getOrDefault("source", "UNKNOWN_SOURCE").toString();
        String logType = rawMap.getOrDefault("logType", "GENERIC").toString();
        
        LogSeverity severity = LogSeverity.INFO;
        if (rawMap.containsKey("severity")) {
            try {
                severity = LogSeverity.valueOf(rawMap.get("severity").toString().toUpperCase());
            } catch (IllegalArgumentException e) {
                // Default to INFO on invalid severity string
            }
        }
        
        Map<String, Object> payload = rawMap.containsKey("payload") && rawMap.get("payload") instanceof Map
            ? (Map<String, Object>) rawMap.get("payload")
            : rawMap; // Use whole map if no nested payload field is present
            
        Map<String, String> metadata = rawMap.containsKey("metadata") && rawMap.get("metadata") instanceof Map
            ? (Map<String, String>) rawMap.get("metadata")
            : Map.of();

        return new LogEvent(id, timestamp, source, logType, severity, payload, metadata);
    }
}
