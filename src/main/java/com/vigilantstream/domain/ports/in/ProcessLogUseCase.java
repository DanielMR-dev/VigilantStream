package com.vigilantstream.domain.ports.in;

import com.vigilantstream.domain.model.LogEvent;

public interface ProcessLogUseCase {
    void process(LogEvent event);
}
