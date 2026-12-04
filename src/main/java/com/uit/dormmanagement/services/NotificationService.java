package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.response.notification.NotificationDetailResponse;
import com.uit.dormmanagement.dtos.response.notification.NotificationSummaryResponse;
import com.uit.dormmanagement.enums.NotificationEventType;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationService {

  Page<NotificationSummaryResponse> getMyNotifications(
      UUID tenantUserId, Pageable pageable, Boolean unreadOnly);

  NotificationDetailResponse getNotificationById(UUID tenantUserId, UUID notificationId);

  void markAsRead(UUID tenantUserId, UUID notificationId);

  void markAllAsRead(UUID tenantUserId);

  long getUnreadCount(UUID tenantUserId);

  void createNotification(
      UUID tenantId, NotificationEventType eventType, String title, String body, String dedupeKey);
}
