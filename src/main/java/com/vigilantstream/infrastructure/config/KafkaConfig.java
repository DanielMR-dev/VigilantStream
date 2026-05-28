package com.vigilantstream.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.kafka.listener.ContainerProperties;

@Configuration
public class KafkaConfig {

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory) {
        
        ConcurrentKafkaListenerContainerFactory<String, String> factory = 
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        
        // Use a task executor configured to spawn virtual threads
        SimpleAsyncTaskExecutor virtualThreadExecutor = new SimpleAsyncTaskExecutor("kafka-vt-");
        virtualThreadExecutor.setVirtualThreads(true);
        
        factory.getContainerProperties().setListenerTaskExecutor(virtualThreadExecutor);
        
        // Resilient acknowledgment mode (MANUAL_IMMEDIATE)
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        
        return factory;
    }
}
