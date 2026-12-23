package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.notification.MarkAllNotificationsReadResponse;
import com.uit.dormmanagement.dtos.response.notification.TenantNotificationResponse;
import com.uit.dormmanagement.dtos.response.notification.UnreadNotificationCountResponse;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.Vehicle;
import com.uit.dormmanagement.entities.VehicleChangeRequest;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.PaymentMethod;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface NotificationService {

  PageResponse<TenantNotificationResponse> getMyNotifications(
      UUID tenantUserId, boolean unreadOnly, NotificationEventType eventType, Pageable pageable);

  TenantNotificationResponse getNotificationById(UUID tenantUserId, UUID notificationId);

  UnreadNotificationCountResponse getUnreadCount(UUID tenantUserId);

  TenantNotificationResponse markAsRead(UUID tenantUserId, UUID notificationId);

  MarkAllNotificationsReadResponse markAllAsRead(UUID tenantUserId);

  void notifyInvoiceIssued(Invoice invoice);

  void notifyPaymentConfirmed(Invoice invoice, PaymentMethod paymentMethod);

  void notifyPaymentProofRejected(Invoice invoice, Instant rejectedProofSubmittedAt);

  void notifyVehicleRegistrationRejected(Vehicle vehicle, String reason);

  void notifyVehicleChangeApproved(VehicleChangeRequest request, Vehicle newVehicle);

  void notifyVehicleChangeRejected(VehicleChangeRequest request, String reason);

  void notifyViolationCreated(
      Tenant tenant,
      UUID violationId,
      String violationCode,
      ViolationType violationType,
      ViolationLevel violationLevel,
      LocalDate occurredOn,
      BigDecimal fineAmount,
      String note);

  boolean createIfAbsent(
      Tenant tenant, NotificationEventType eventType, String title, String body, String dedupeKey);

  void createNotification(
      UUID tenantId, NotificationEventType eventType, String title, String body, String dedupeKey);
}
