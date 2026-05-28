package com.vigilantstream.infrastructure.config;

import com.vigilantstream.domain.service.CorrelationEngine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {

    @Bean
    public CorrelationEngine correlationEngine() {
        return new CorrelationEngine();
    }
}
