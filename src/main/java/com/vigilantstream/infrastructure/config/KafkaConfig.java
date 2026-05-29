package com.vigilantstream.infrastructure.config;

import com.vigilantstream.domain.model.LogParsingException;
import com.vigilantstream.domain.ports.out.DeadLetterPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration
public class KafkaConfig {

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory,
            DeadLetterPort deadLetterPort) {
        
        ConcurrentKafkaListenerContainerFactory<String, String> factory = 
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        
        // Use a task executor configured to spawn virtual threads
        SimpleAsyncTaskExecutor virtualThreadExecutor = new SimpleAsyncTaskExecutor("kafka-vt-");
        virtualThreadExecutor.setVirtualThreads(true);
        
        factory.getContainerProperties().setListenerTaskExecutor(virtualThreadExecutor);
        
        // Resilient acknowledgment mode (RECORD: auto-commit after success/recovery)
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        
        // Dead Letter Queue: DefaultErrorHandler with exponential backoff
        // Exhausted retries → send to DLQ via DeadLetterPort
        ExponentialBackOff backOff = new ExponentialBackOff(1000L, 2.0);
        backOff.setMaxElapsedTime(300_000L);
        
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
            (record, exception) -> {
                deadLetterPort.sendToDeadLetter(
                    record.value() != null ? record.value().toString() : "null",
                    exception.getMessage(),
                    record.topic()
                );
            },
            backOff
        );

        errorHandler.addNotRetryableExceptions(LogParsingException.class);

        factory.setCommonErrorHandler(errorHandler);
        
        return factory;
    }
}
