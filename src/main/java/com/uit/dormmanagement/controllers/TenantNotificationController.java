package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.base.SuccessResponse;
import com.uit.dormmanagement.dtos.response.notification.NotificationDetailResponse;
import com.uit.dormmanagement.dtos.response.notification.NotificationSummaryResponse;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Notifications (Tenant)", description = "Notification endpoints for tenants")
@RestController
@RequestMapping("/api/v1/tenant/notifications")
@RequiredArgsConstructor
public class TenantNotificationController {

  private final NotificationService notificationService;
  private final ResponseFactory responseFactory;

  @Operation(
      summary = "Get my notifications",
      description = "Retrieve paginated list of my notifications with optional unread-only filter")
  @PreAuthorize("hasRole('TENANT')")
  @GetMapping
  public ResponseEntity<SingleResponse<PageResponse<NotificationSummaryResponse>>>
      getMyNotifications(
          @AuthenticationPrincipal UserPrincipal principal,
          Pageable pageable,
          @RequestParam(required = false) Boolean unreadOnly) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    Page<NotificationSummaryResponse> page =
        notificationService.getMyNotifications(tenantUserId, pageable, unreadOnly);
    return responseFactory.successPage(page, "Lấy danh sách thông báo thành công");
  }

  @Operation(
      summary = "Get unread notification count",
      description = "Get count of unread notifications for badge display")
  @PreAuthorize("hasRole('TENANT')")
  @GetMapping("/unread-count")
  public ResponseEntity<SingleResponse<Long>> getUnreadCount(
      @AuthenticationPrincipal UserPrincipal principal) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    long count = notificationService.getUnreadCount(tenantUserId);
    return responseFactory.success(count, "Lấy số lượng thông báo chưa đọc thành công");
  }

  @Operation(
      summary = "Get notification detail",
      description = "Retrieve notification details by ID")
  @PreAuthorize("hasRole('TENANT')")
  @GetMapping("/{id}")
  public ResponseEntity<SingleResponse<NotificationDetailResponse>> getNotificationById(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    NotificationDetailResponse response = notificationService.getNotificationById(tenantUserId, id);
    return responseFactory.success(response, "Lấy chi tiết thông báo thành công");
  }

  @Operation(
      summary = "Mark notification as read",
      description = "Mark a single notification as read")
  @PreAuthorize("hasRole('TENANT')")
  @PatchMapping("/{id}/read")
  public ResponseEntity<SuccessResponse> markAsRead(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    notificationService.markAsRead(tenantUserId, id);
    return responseFactory.success("Đánh dấu đã đọc thành công");
  }

  @Operation(
      summary = "Mark all notifications as read",
      description = "Mark all unread notifications as read")
  @PreAuthorize("hasRole('TENANT')")
  @PatchMapping("/read-all")
  public ResponseEntity<SuccessResponse> markAllAsRead(
      @AuthenticationPrincipal UserPrincipal principal) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    notificationService.markAllAsRead(tenantUserId);
    return responseFactory.success("Đánh dấu tất cả đã đọc thành công");
  }
}
