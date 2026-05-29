package com.vigilantstream.infrastructure.adapters.out.http;

import java.time.ZonedDateTime;
import java.util.UUID;

public record CriticalAlertNotificationDTO(
    UUID alertId,
    String ruleName,
    String severity,
    String targetIp,
    String detailMessage,
    ZonedDateTime createdAt,
    String status,
    String environmentInfo
) {}
