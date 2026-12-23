package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.notification.MarkAllNotificationsReadResponse;
import com.uit.dormmanagement.dtos.response.notification.TenantNotificationResponse;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Notifications (Tenant)",
    description = "System-generated tenant notifications bell inbox (FR-27)")
@RestController
@RequestMapping("/api/v1/tenant/notifications")
@PreAuthorize("hasRole('TENANT')")
@RequiredArgsConstructor
public class TenantNotificationController extends AbstractBaseController {

  private final NotificationService notificationService;

  @Operation(
      summary = "Get my notifications",
      description =
          "Retrieve paged system-generated notifications for the authenticated tenant with optional unreadOnly and eventType filters (FR-27)")
  @GetMapping
  public ResponseEntity<SingleResponse<PageResponse<TenantNotificationResponse>>> getNotifications(
      @AuthenticationPrincipal UserPrincipal principal,
      @RequestParam(defaultValue = "false") boolean unreadOnly,
      @RequestParam(required = false) NotificationEventType eventType,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    PageResponse<TenantNotificationResponse> response =
        notificationService.getMyNotifications(tenantUserId, unreadOnly, eventType, pageable);
    return responseFactory.success(response, "Lấy danh sách thông báo thành công");
  }

  @Operation(
      summary = "Get my unread notification count",
      description =
          "Retrieve unread notification count for the authenticated tenant bell badge (FR-27)")
  @GetMapping("/unread-count")
  public ResponseEntity<SingleResponse<Long>> getUnreadCount(
      @AuthenticationPrincipal UserPrincipal principal) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    long unreadCount = notificationService.getUnreadCount(tenantUserId).unreadCount();
    return responseFactory.success(unreadCount, "Lấy số lượng thông báo chưa đọc thành công");
  }

  @Operation(
      summary = "Get notification detail",
      description = "Retrieve a single notification owned by the authenticated tenant by ID")
  @GetMapping("/{id}")
  public ResponseEntity<SingleResponse<TenantNotificationResponse>> getNotificationById(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    TenantNotificationResponse response =
        notificationService.getNotificationById(tenantUserId, id);
    return responseFactory.success(response, "Lấy chi tiết thông báo thành công");
  }

  @Operation(
      summary = "Mark notification as read",
      description =
          "Mark a single notification owned by the authenticated tenant as read; returns 404 NOTIFICATION_404 if missing or owned by another tenant (FR-27)")
  @PatchMapping("/{id}/read")
  public ResponseEntity<SingleResponse<TenantNotificationResponse>> markAsRead(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    TenantNotificationResponse response = notificationService.markAsRead(tenantUserId, id);
    return responseFactory.success(response, "Đánh dấu thông báo đã đọc thành công");
  }

  @Operation(
      summary = "Mark all notifications as read",
      description =
          "Atomically mark all unread notifications of the authenticated tenant as read (FR-27)")
  @PatchMapping("/read-all")
  public ResponseEntity<SingleResponse<MarkAllNotificationsReadResponse>> markAllAsRead(
      @AuthenticationPrincipal UserPrincipal principal) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    MarkAllNotificationsReadResponse response = notificationService.markAllAsRead(tenantUserId);
    return responseFactory.success(response, "Đánh dấu tất cả thông báo đã đọc thành công");
  }
}
