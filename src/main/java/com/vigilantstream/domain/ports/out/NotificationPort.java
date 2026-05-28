package com.vigilantstream.domain.ports.out;

import com.vigilantstream.domain.model.SecurityAlert;

public interface NotificationPort {
    void sendCriticalNotification(SecurityAlert alert);
}
