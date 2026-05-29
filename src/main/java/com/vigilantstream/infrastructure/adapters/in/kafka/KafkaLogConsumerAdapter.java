package com.vigilantstream.infrastructure.adapters.in.kafka;

import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.ports.in.ProcessLogUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class KafkaLogConsumerAdapter {

    private static final Logger log = LoggerFactory.getLogger(KafkaLogConsumerAdapter.class);

    // ReDoS-safe linear regex: matches "[timestamp] [source_ip] [event_type] [username] [raw_message]"
    private static final Pattern LOG_PATTERN = Pattern.compile("^(\\S+)\\s+(\\S+)\\s+(\\S+)(?:\\s+(\\S+))?(?:\\s+(.*))?$");

    private final ProcessLogUseCase processLogUseCase;

    public KafkaLogConsumerAdapter(ProcessLogUseCase processLogUseCase) {
        this.processLogUseCase = processLogUseCase;
    }

    @KafkaListener(
        topics = "${app.topics.raw-logs:raw-logs}",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        log.info("Received raw log on partition {} offset {} with key: {}", 
                 record.partition(), record.offset(), record.key());
        
        String rawMessage = record.value();
        if (rawMessage == null || rawMessage.isBlank()) {
            acknowledgment.acknowledge();
            return;
        }

        try {
            LogEvent event = parseLogMessage(rawMessage);
            
            // Execute business use case
            processLogUseCase.process(event);
            
            // Commit offset manually after successful processing
            acknowledgment.acknowledge();
            
        } catch (Exception e) {
            log.error("Failed to process message from raw-logs topic. Raw message: {}", rawMessage, e);
            acknowledgment.acknowledge(); // Acknowledge to prevent blocking partition
        }
    }

    private LogEvent parseLogMessage(String rawMessage) {
        Matcher matcher = LOG_PATTERN.matcher(rawMessage.trim());
        
        UUID id = UUID.randomUUID();
        ZonedDateTime timestamp = ZonedDateTime.now();
        String sourceIp = "0.0.0.0";
        String eventType = "UNKNOWN";
        String username = null;
        String messageBody = rawMessage;

        if (matcher.matches()) {
            String timestampStr = matcher.group(1);
            String parsedIp = matcher.group(2);
            String parsedType = matcher.group(3);
            String parsedUser = matcher.group(4);
            String parsedBody = matcher.group(5);

            // Parse timestamp safely
            try {
                timestamp = ZonedDateTime.parse(timestampStr);
            } catch (Exception e) {
                // Keep default now()
            }

            sourceIp = parsedIp;
            eventType = parsedType;
            username = (parsedUser != null && !parsedUser.isBlank() && !"-".equals(parsedUser)) ? parsedUser : null;
            messageBody = (parsedBody != null && !parsedBody.isBlank()) ? parsedBody : rawMessage;
        } else {
            log.warn("Log message did not match standard format. Applying fallback parsing for: {}", rawMessage);
        }

        return new LogEvent(id, timestamp, sourceIp, eventType, username, messageBody);
    }
}
