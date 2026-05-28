package com.vigilantstream.domain.ports.out;

import com.vigilantstream.domain.model.SecurityAlert;

public interface EventPublisherPort {
    void publishAlert(SecurityAlert alert);
}
