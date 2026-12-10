package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.dtos.response.notification.NotificationDetailResponse;
import com.uit.dormmanagement.dtos.response.notification.NotificationSummaryResponse;
import com.uit.dormmanagement.entities.Notification;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.NotificationErrorCode;
import com.uit.dormmanagement.repositories.NotificationRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.services.NotificationService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

  private final NotificationRepository notificationRepository;
  private final TenantRepository tenantRepository;

  @Override
  @Transactional(readOnly = true)
  public Page<NotificationSummaryResponse> getMyNotifications(
      UUID tenantUserId, Pageable pageable, Boolean unreadOnly) {
    Tenant tenant =
        tenantRepository
            .findByUserId(tenantUserId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    if (Boolean.TRUE.equals(unreadOnly)) {
      return notificationRepository
          .findByTenantIdAndReadAtIsNullOrderByCreatedAtDesc(tenant.getId(), pageable)
          .map(this::toSummaryResponse);
    }

    return notificationRepository
        .findByTenantIdOrderByCreatedAtDesc(tenant.getId(), pageable)
        .map(this::toSummaryResponse);
  }

  @Override
  @Transactional(readOnly = true)
  public NotificationDetailResponse getNotificationById(UUID tenantUserId, UUID notificationId) {
    Tenant tenant =
        tenantRepository
            .findByUserId(tenantUserId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    Notification notification =
        notificationRepository
            .findById(notificationId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    if (!notification.getTenant().getId().equals(tenant.getId())) {
      throw new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND);
    }

    return toDetailResponse(notification);
  }

  @Override
  @Transactional
  public void markAsRead(UUID tenantUserId, UUID notificationId) {
    Tenant tenant =
        tenantRepository
            .findByUserIdForUpdate(tenantUserId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    Notification notification =
        notificationRepository
            .findById(notificationId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    if (!notification.getTenant().getId().equals(tenant.getId())) {
      throw new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND);
    }

    if (notification.getReadAt() != null) {
      throw new BaseAppException(NotificationErrorCode.NOTIFICATION_ALREADY_READ);
    }

    notification.setReadAt(Instant.now());
    notificationRepository.save(notification);
    log.info("Marked notification {} as read for tenant {}", notificationId, tenant.getId());
  }

  @Override
  @Transactional
  public void markAllAsRead(UUID tenantUserId) {
    Tenant tenant =
        tenantRepository
            .findByUserIdForUpdate(tenantUserId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    List<Notification> unreadNotifications =
        notificationRepository.findByTenantIdAndReadAtIsNull(tenant.getId());
    Instant now = Instant.now();
    unreadNotifications.forEach(n -> n.setReadAt(now));
    notificationRepository.saveAll(unreadNotifications);
    log.info(
        "Marked {} notifications as read for tenant {}",
        unreadNotifications.size(),
        tenant.getId());
  }

  @Override
  @Transactional(readOnly = true)
  public long getUnreadCount(UUID tenantUserId) {
    Tenant tenant =
        tenantRepository
            .findByUserId(tenantUserId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    return notificationRepository.countByTenantIdAndReadAtIsNull(tenant.getId());
  }

  @Override
  @Transactional
  public void createNotification(
      UUID tenantId, NotificationEventType eventType, String title, String body, String dedupeKey) {
    if (dedupeKey != null && notificationRepository.existsByDedupeKey(dedupeKey)) {
      log.debug("Notification with dedupeKey {} already exists, skipping", dedupeKey);
      return;
    }

    Tenant tenant =
        tenantRepository
            .findById(tenantId)
            .orElseThrow(() -> new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    Notification notification =
        Notification.builder()
            .tenant(tenant)
            .eventType(eventType)
            .title(title)
            .body(body)
            .dedupeKey(dedupeKey)
            .build();

    notificationRepository.save(notification);
    log.info("Created notification for tenant {}: {}", tenantId, eventType);
  }

  private NotificationSummaryResponse toSummaryResponse(Notification notification) {
    return NotificationSummaryResponse.builder()
        .id(notification.getId())
        .eventType(notification.getEventType())
        .title(notification.getTitle())
        .body(notification.getBody())
        .read(notification.getReadAt() != null)
        .createdAt(notification.getCreatedAt())
        .build();
  }

  private NotificationDetailResponse toDetailResponse(Notification notification) {
    return NotificationDetailResponse.builder()
        .id(notification.getId())
        .eventType(notification.getEventType())
        .title(notification.getTitle())
        .body(notification.getBody())
        .read(notification.getReadAt() != null)
        .readAt(notification.getReadAt())
        .createdAt(notification.getCreatedAt())
        .build();
  }
}
