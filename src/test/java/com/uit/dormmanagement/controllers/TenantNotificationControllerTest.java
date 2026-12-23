package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.notification.MarkAllNotificationsReadResponse;
import com.uit.dormmanagement.dtos.response.notification.TenantNotificationResponse;
import com.uit.dormmanagement.dtos.response.notification.UnreadNotificationCountResponse;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.exceptions.AppExceptionHandler;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.NotificationErrorCode;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.NotificationService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@ExtendWith(MockitoExtension.class)
class TenantNotificationControllerTest {

  @Mock private NotificationService notificationService;

  @InjectMocks private TenantNotificationController controller;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();

  private UUID tenantUserId;
  private UUID notificationId;
  private TenantNotificationResponse unreadNotification;
  private TenantNotificationResponse readNotification;

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(controller, "responseFactory", responseFactory);

    tenantUserId = UUID.randomUUID();
    notificationId = UUID.randomUUID();

    UserPrincipal tenantPrincipal =
        UserPrincipal.create(
            User.builder()
                .id(tenantUserId)
                .email("tenant.notif@uit.edu.vn")
                .passwordHash("hashed")
                .role(UserRole.TENANT)
                .status(UserStatus.ACTIVE)
                .build());

    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(
                principalResolverFor(tenantPrincipal), new PageableHandlerMethodArgumentResolver())
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();

    unreadNotification =
        TenantNotificationResponse.builder()
            .id(notificationId)
            .eventType(NotificationEventType.INVOICE_OVERDUE)
            .title("Hóa đơn tiền thuê quá hạn thanh toán")
            .body("Hóa đơn INV-202610-001 đã quá hạn thanh toán.")
            .read(false)
            .readAt(null)
            .createdAt(Instant.parse("2026-11-06T01:00:00Z"))
            .build();

    readNotification =
        TenantNotificationResponse.builder()
            .id(notificationId)
            .eventType(NotificationEventType.INVOICE_OVERDUE)
            .title("Hóa đơn tiền thuê quá hạn thanh toán")
            .body("Hóa đơn INV-202610-001 đã quá hạn thanh toán.")
            .read(true)
            .readAt(Instant.parse("2026-11-10T01:00:00Z"))
            .createdAt(Instant.parse("2026-11-06T01:00:00Z"))
            .build();
  }

  @Test
  @DisplayName(
      "GET /api/v1/tenant/notifications: forwards default and explicit filters/pagination and returns PageResponse")
  void getNotifications_success_returnsPagedList() throws Exception {
    PageResponse<TenantNotificationResponse> page =
        PageResponse.<TenantNotificationResponse>builder()
            .items(List.of(unreadNotification))
            .page(0)
            .size(20)
            .totalElements(1L)
            .totalPages(1)
            .last(true)
            .build();

    when(notificationService.getMyNotifications(
            eq(tenantUserId), eq(false), isNull(), any(Pageable.class)))
        .thenReturn(page);

    mockMvc
        .perform(get("/api/v1/tenant/notifications"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Lấy danh sách thông báo thành công"))
        .andExpect(jsonPath("$.data.items.length()").value(1))
        .andExpect(jsonPath("$.data.items[0].id").value(notificationId.toString()))
        .andExpect(jsonPath("$.data.items[0].eventType").value("INVOICE_OVERDUE"))
        .andExpect(jsonPath("$.data.items[0].read").value(false))
        .andExpect(jsonPath("$.data.items[0].readAt").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.page").value(0))
        .andExpect(jsonPath("$.data.size").value(20))
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.totalPages").value(1))
        .andExpect(jsonPath("$.data.last").value(true));

    ArgumentCaptor<Pageable> defaultPageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(notificationService)
        .getMyNotifications(eq(tenantUserId), eq(false), isNull(), defaultPageableCaptor.capture());
    Pageable defaultPageable = defaultPageableCaptor.getValue();
    assertThat(defaultPageable.getPageNumber()).isEqualTo(0);
    assertThat(defaultPageable.getPageSize()).isEqualTo(20);
    assertThat(defaultPageable.getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt"));

    PageResponse<TenantNotificationResponse> filteredPage =
        PageResponse.<TenantNotificationResponse>builder()
            .items(List.of(unreadNotification))
            .page(1)
            .size(10)
            .totalElements(11L)
            .totalPages(2)
            .last(true)
            .build();
    when(notificationService.getMyNotifications(
            eq(tenantUserId),
            eq(true),
            eq(NotificationEventType.INVOICE_OVERDUE),
            any(Pageable.class)))
        .thenReturn(filteredPage);

    mockMvc
        .perform(
            get("/api/v1/tenant/notifications")
                .param("unreadOnly", "true")
                .param("eventType", "INVOICE_OVERDUE")
                .param("page", "1")
                .param("size", "10")
                .param("sort", "eventType,asc"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(10))
        .andExpect(jsonPath("$.data.totalElements").value(11));

    ArgumentCaptor<Pageable> explicitPageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(notificationService)
        .getMyNotifications(
            eq(tenantUserId),
            eq(true),
            eq(NotificationEventType.INVOICE_OVERDUE),
            explicitPageableCaptor.capture());
    Pageable explicitPageable = explicitPageableCaptor.getValue();
    assertThat(explicitPageable.getPageNumber()).isEqualTo(1);
    assertThat(explicitPageable.getPageSize()).isEqualTo(10);
    assertThat(explicitPageable.getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "eventType"));

    verifyNoMoreInteractions(notificationService);
  }

  @Test
  @DisplayName("GET /api/v1/tenant/notifications/unread-count: returns unread count as Long")
  void getUnreadCount_success_returnsCount() throws Exception {
    when(notificationService.getUnreadCount(tenantUserId))
        .thenReturn(UnreadNotificationCountResponse.builder().unreadCount(5L).build());

    mockMvc
        .perform(get("/api/v1/tenant/notifications/unread-count"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Lấy số lượng thông báo chưa đọc thành công"))
        .andExpect(jsonPath("$.data").value(5));

    verify(notificationService).getUnreadCount(tenantUserId);
    verifyNoMoreInteractions(notificationService);
  }

  @Test
  @DisplayName("GET /api/v1/tenant/notifications/{id}: returns notification detail")
  void getNotificationById_success_returnsDetail() throws Exception {
    when(notificationService.getNotificationById(tenantUserId, notificationId))
        .thenReturn(unreadNotification);

    mockMvc
        .perform(get("/api/v1/tenant/notifications/{id}", notificationId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Lấy chi tiết thông báo thành công"))
        .andExpect(jsonPath("$.data.id").value(notificationId.toString()))
        .andExpect(jsonPath("$.data.eventType").value("INVOICE_OVERDUE"));

    verify(notificationService).getNotificationById(tenantUserId, notificationId);
    verifyNoMoreInteractions(notificationService);
  }

  @Test
  @DisplayName("PATCH /api/v1/tenant/notifications/{id}/read: returns read notification")
  void markAsRead_success_returnsUpdatedNotification() throws Exception {
    when(notificationService.markAsRead(tenantUserId, notificationId)).thenReturn(readNotification);

    mockMvc
        .perform(patch("/api/v1/tenant/notifications/{id}/read", notificationId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Đánh dấu thông báo đã đọc thành công"))
        .andExpect(jsonPath("$.data.id").value(notificationId.toString()))
        .andExpect(jsonPath("$.data.read").value(true))
        .andExpect(jsonPath("$.data.readAt").value("2026-11-10T01:00:00Z"));

    verify(notificationService).markAsRead(tenantUserId, notificationId);
    verifyNoMoreInteractions(notificationService);
  }

  @Test
  @DisplayName(
      "PATCH /api/v1/tenant/notifications/{id}/read: missing or cross-tenant returns 404 NOTIFICATION_404")
  void markAsRead_notFoundOrCrossTenant_returns404() throws Exception {
    when(notificationService.markAsRead(tenantUserId, notificationId))
        .thenThrow(new BaseAppException(NotificationErrorCode.NOTIFICATION_NOT_FOUND));

    mockMvc
        .perform(patch("/api/v1/tenant/notifications/{id}/read", notificationId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.httpStatus").value(404))
        .andExpect(jsonPath("$.errorCode").value("NOTIFICATION_404"))
        .andExpect(
            jsonPath("$.message").value(NotificationErrorCode.NOTIFICATION_NOT_FOUND.getMessage()))
        .andExpect(
            jsonPath("$.path").value("/api/v1/tenant/notifications/" + notificationId + "/read"));

    verify(notificationService).markAsRead(tenantUserId, notificationId);
    verifyNoMoreInteractions(notificationService);
  }

  @Test
  @DisplayName("PATCH /api/v1/tenant/notifications/read-all: returns updatedCount")
  void markAllAsRead_success_returnsUpdatedCount() throws Exception {
    when(notificationService.markAllAsRead(tenantUserId))
        .thenReturn(MarkAllNotificationsReadResponse.builder().updatedCount(3L).build());

    mockMvc
        .perform(patch("/api/v1/tenant/notifications/read-all"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Đánh dấu tất cả thông báo đã đọc thành công"))
        .andExpect(jsonPath("$.data.updatedCount").value(3));

    verify(notificationService).markAllAsRead(tenantUserId);
    verifyNoMoreInteractions(notificationService);
  }

  private static HandlerMethodArgumentResolver principalResolverFor(UserPrincipal principal) {
    return new HandlerMethodArgumentResolver() {
      @Override
      public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
            && parameter.getParameterType().isAssignableFrom(UserPrincipal.class);
      }

      @Override
      public Object resolveArgument(
          MethodParameter parameter,
          ModelAndViewContainer mavContainer,
          NativeWebRequest webRequest,
          WebDataBinderFactory binderFactory) {
        return principal;
      }
    };
  }
}
