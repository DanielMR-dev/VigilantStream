package com.vigilantstream.infrastructure.adapters.out.http;

import com.vigilantstream.domain.model.LogSeverity;
import java.time.Instant;
import java.util.UUID;

public record CriticalAlertNotificationDTO(
    UUID alertId,
    UUID triggerEventId,
    Instant alertTimestamp,
    String ruleName,
    LogSeverity severity,
    String detailMessage,
    String environmentInfo
) {}
