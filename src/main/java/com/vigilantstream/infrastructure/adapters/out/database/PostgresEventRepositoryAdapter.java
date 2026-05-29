package com.vigilantstream.infrastructure.adapters.out.database;

import com.vigilantstream.domain.model.LogEvent;
import com.vigilantstream.domain.ports.out.EventRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class PostgresEventRepositoryAdapter implements EventRepositoryPort {

    private final JpaLogEventRepository jpaLogEventRepository;

    public PostgresEventRepositoryAdapter(JpaLogEventRepository jpaLogEventRepository) {
        this.jpaLogEventRepository = jpaLogEventRepository;
    }

    @Override
    public LogEvent save(LogEvent event) {
        LogEventEntity entity = LogEventEntity.fromDomain(event);
        LogEventEntity savedEntity = jpaLogEventRepository.save(entity);
        return savedEntity.toDomain();
    }
}
