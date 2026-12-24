package com.uit.dormmanagement.dtos.response.notification;

import lombok.Builder;

@Builder
public record UnreadNotificationCountResponse(long unreadCount) {}
