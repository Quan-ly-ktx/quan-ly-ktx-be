package com.uit.dormmanagement.dtos.response.notification;

import com.uit.dormmanagement.enums.NotificationEventType;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record TenantNotificationResponse(
    UUID id,
    NotificationEventType eventType,
    String title,
    String body,
    boolean read,
    Instant readAt,
    Instant createdAt) {}
