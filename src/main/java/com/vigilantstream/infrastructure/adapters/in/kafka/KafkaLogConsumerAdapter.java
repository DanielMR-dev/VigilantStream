package com.vigilantstream.infrastructure.adapters.in.kafka;

import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.model.LogParsingException;
import com.vigilantstream.domain.ports.in.ProcessLogUseCase;
import com.vigilantstream.domain.ports.out.DeadLetterPort;
import com.vigilantstream.domain.ports.out.LogParserPort;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Kafka consumer adapter that ingests raw log messages from the {@code raw-logs} topic.
 * Delegates parsing to a {@link LogParserPort} (composite parser by default) and processing
 * to the application use case.
 *
 * <p>Uses {@code AckMode.RECORD} with differentiated error handling:</p>
 * <ul>
 *   <li><b>LogParsingException</b> (irrecoverable): sends to DLQ; container auto-commits after return.</li>
 *   <li><b>Other exceptions</b> (infrastructure recoverable): re-throws, letting the
 *       {@code DefaultErrorHandler} manage retries and eventual DLQ delivery.</li>
 *   <li><b>Null/blank messages</b>: sent directly to DLQ with a descriptive reason.</li>
 * </ul>
 */
@Component
public class KafkaLogConsumerAdapter {

    private static final Logger log = LoggerFactory.getLogger(KafkaLogConsumerAdapter.class);

    private final ProcessLogUseCase processLogUseCase;
    private final LogParserPort logParserPort;
    private final DeadLetterPort deadLetterPort;

    public KafkaLogConsumerAdapter(ProcessLogUseCase processLogUseCase,
                                   LogParserPort logParserPort,
                                   DeadLetterPort deadLetterPort) {
        this.processLogUseCase = processLogUseCase;
        this.logParserPort = logParserPort;
        this.deadLetterPort = deadLetterPort;
    }

    @KafkaListener(
        topics = "${app.topics.raw-logs:raw-logs}",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void onMessage(ConsumerRecord<String, String> record) {
        log.info("Received raw log on partition {} offset {} with key: {}",
                 record.partition(), record.offset(), record.key());

        String rawMessage = record.value();
        if (rawMessage == null || rawMessage.isBlank()) {
            deadLetterPort.sendToDeadLetter(
                rawMessage != null ? rawMessage : "null",
                "Received null or blank message — no parser applicable",
                record.topic()
            );
            return;
        }

        try {
            LogEvent event = logParserPort.parse(rawMessage);
            processLogUseCase.process(event);
        } catch (LogParsingException e) {
            log.error("Parsing failed for message: {}", rawMessage, e);
            deadLetterPort.sendToDeadLetter(rawMessage, e.getMessage(), record.topic());
        } catch (Exception e) {
            log.error("Infrastructure error processing message: {}", rawMessage, e);
            throw e; // DefaultErrorHandler manages retries and eventual DLQ + commit
        }
    }
}
