package com.vigilantstream.domain.ports.out;

import com.vigilantstream.domain.model.LogEvent;

public interface EventRepositoryPort {
    LogEvent save(LogEvent event);
}
