package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.notification.MarkAllNotificationsReadResponse;
import com.uit.dormmanagement.dtos.response.notification.TenantNotificationResponse;
import com.uit.dormmanagement.dtos.response.notification.UnreadNotificationCountResponse;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Notification;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.Vehicle;
import com.uit.dormmanagement.entities.VehicleChangeRequest;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.PaymentMethod;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.VehicleType;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.NotificationErrorCode;
import com.uit.dormmanagement.exceptions.error.TenantErrorCode;
import com.uit.dormmanagement.repositories.NotificationRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.services.impl.NotificationServiceImpl;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-11-10T01:00:00Z");

  @Mock private NotificationRepository notificationRepository;
  @Mock private TenantRepository tenantRepository;

  private NotificationServiceImpl service;
  private UUID tenantUserId;
  private UUID tenantId;
  private Tenant activeTenant;
  private Contract contract;
  private Invoice invoice;

  @BeforeEach
  void setUp() {
    service =
        new NotificationServiceImpl(
            Clock.fixed(FIXED_NOW, TimeConfig.DORM_ZONE), notificationRepository, tenantRepository);

    tenantUserId = UUID.randomUUID();
    tenantId = UUID.randomUUID();
    activeTenant =
        Tenant.builder()
            .id(tenantId)
            .tenantCode("NT-2026-0001")
            .fullName("Nguyễn Văn A")
            .residentStatus(ResidentStatus.ACTIVE)
            .build();
    contract = Contract.builder().id(UUID.randomUUID()).tenant(activeTenant).build();
    invoice =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202611-HD-2026-0001")
            .contract(contract)
            .billingPeriod(LocalDate.of(2026, 11, 1))
            .amount(new BigDecimal("1500000"))
            .dueOn(LocalDate.of(2026, 11, 5))
            .build();
  }

  @Test
  @DisplayName(
      "System event emitters cover all business & violation event types with exact dedupe keys")
  void systemEventEmitters_coverAllEventTypesAndDedupeKeys() {
    when(notificationRepository.existsByDedupeKey(any())).thenReturn(false);
    when(notificationRepository.saveAndFlush(any(Notification.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    service.notifyInvoiceIssued(invoice);
    service.notifyPaymentConfirmed(invoice, PaymentMethod.CASH);
    service.notifyPaymentConfirmed(invoice, PaymentMethod.VIETQR_TRANSFER);

    Instant rejectedAt = Instant.parse("2026-11-02T04:15:30Z");
    service.notifyPaymentProofRejected(invoice, rejectedAt);
    service.notifyPaymentProofRejected(invoice, null);

    Vehicle scooter =
        Vehicle.builder()
            .id(UUID.randomUUID())
            .tenant(activeTenant)
            .vehicleType(VehicleType.SCOOTER)
            .licensePlate("59-X3 123.45")
            .brand("Honda")
            .color("Đen")
            .build();
    service.notifyVehicleRegistrationRejected(scooter, "Ảnh cà vẹt mờ");

    Vehicle bicycle =
        Vehicle.builder()
            .id(UUID.randomUUID())
            .tenant(activeTenant)
            .vehicleType(VehicleType.BICYCLE)
            .licensePlate(null)
            .brand("Thống Nhất")
            .color("Xanh")
            .build();
    service.notifyVehicleRegistrationRejected(bicycle, null);

    Vehicle oldVehicle =
        Vehicle.builder().id(UUID.randomUUID()).tenant(activeTenant).cardCode("CARD-001").build();
    Vehicle newVehicle =
        Vehicle.builder()
            .id(UUID.randomUUID())
            .tenant(activeTenant)
            .licensePlate("59-X3 999.99")
            .cardCode("CARD-001")
            .build();
    VehicleChangeRequest changeRequest =
        VehicleChangeRequest.builder()
            .id(UUID.randomUUID())
            .tenant(activeTenant)
            .currentVehicle(oldVehicle)
            .build();
    service.notifyVehicleChangeApproved(changeRequest, newVehicle);

    VehicleChangeRequest rejectedChangeRequest =
        VehicleChangeRequest.builder()
            .id(UUID.randomUUID())
            .tenant(activeTenant)
            .currentVehicle(oldVehicle)
            .build();
    service.notifyVehicleChangeRejected(rejectedChangeRequest, "Sai thông tin biển số");

    UUID violationId = UUID.randomUUID();
    service.notifyViolationCreated(
        activeTenant,
        violationId,
        "VP-2026-0001",
        ViolationType.NOISE,
        ViolationLevel.FINE,
        LocalDate.of(2026, 11, 9),
        new BigDecimal("200000"),
        "Gây ồn sau 23h");

    // Also cover INVOICE_DUE, INVOICE_OVERDUE, and V2 TICKET_* events so all 13 enum values are
    // tested
    assertThat(
            service.createIfAbsent(
                activeTenant,
                NotificationEventType.INVOICE_DUE,
                "Nhắc nhở hóa đơn đến hạn thanh toán",
                "Hóa đơn đến hạn hôm nay.",
                "INVOICE_DUE:" + invoice.getId() + ":" + invoice.getDueOn()))
        .isTrue();
    assertThat(
            service.createIfAbsent(
                activeTenant,
                NotificationEventType.INVOICE_OVERDUE,
                "Cảnh báo hóa đơn quá hạn thanh toán",
                "Hóa đơn đã quá hạn.",
                "INVOICE_OVERDUE:" + invoice.getId()))
        .isTrue();

    when(tenantRepository.findById(activeTenant.getId())).thenReturn(Optional.of(activeTenant));
    UUID ticketId = UUID.randomUUID();
    service.createNotification(
        activeTenant.getId(),
        NotificationEventType.TICKET_CREATED,
        "Đã tạo sự cố mới",
        "Sự cố SC-001 đã được ghi nhận.",
        "TICKET_CREATED_" + ticketId);
    service.createNotification(
        activeTenant.getId(),
        NotificationEventType.TICKET_ASSIGNED,
        "Sự cố đã được phân công",
        "Sự cố SC-001 đã được phân công.",
        "TICKET_ASSIGNED_" + ticketId);
    service.createNotification(
        activeTenant.getId(),
        NotificationEventType.TICKET_STATUS_UPDATED,
        "Cập nhật trạng thái sự cố",
        "Sự cố SC-001 đang xử lý.",
        "TICKET_STATUS_" + ticketId);
    service.createNotification(
        activeTenant.getId(),
        NotificationEventType.TICKET_RESOLVED,
        "Sự cố đã được giải quyết",
        "Sự cố SC-001 đã hoàn tất.",
        "TICKET_RESOLVED_" + ticketId);

    ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
    verify(notificationRepository, org.mockito.Mockito.times(16)).saveAndFlush(captor.capture());

    List<Notification> saved = captor.getAllValues();
    assertThat(saved)
        .extracting(Notification::getEventType)
        .containsAll(List.of(NotificationEventType.values()));

    assertThat(saved.get(0).getDedupeKey()).isEqualTo("INVOICE_ISSUED:" + invoice.getId());
    assertThat(saved.get(0).getBody()).contains("1.500.000 VNĐ").contains("2026-11-05");

    assertThat(saved.get(1).getDedupeKey()).isEqualTo("PAYMENT_CONFIRMED:" + invoice.getId());
    assertThat(saved.get(1).getBody()).contains("Tiền mặt");
    assertThat(saved.get(2).getBody()).contains("Chuyển khoản VietQR");

    assertThat(saved.get(3).getDedupeKey())
        .isEqualTo("PAYMENT_PROOF_REJECTED:" + invoice.getId() + ":" + rejectedAt.toEpochMilli());
    assertThat(saved.get(4).getDedupeKey())
        .isEqualTo("PAYMENT_PROOF_REJECTED:" + invoice.getId() + ":" + FIXED_NOW.toEpochMilli());

    assertThat(saved.get(5).getDedupeKey())
        .isEqualTo("VEHICLE_REGISTRATION_REJECTED:" + scooter.getId());
    assertThat(saved.get(5).getBody()).contains("59-X3 123.45").contains("Ảnh cà vẹt mờ");
    assertThat(saved.get(6).getBody()).contains("Thống Nhất").contains("Không có lý do cụ thể");

    assertThat(saved.get(7).getDedupeKey())
        .isEqualTo("VEHICLE_CHANGE_APPROVED:" + changeRequest.getId());
    assertThat(saved.get(7).getBody()).contains("CARD-001").contains("59-X3 999.99");

    assertThat(saved.get(8).getDedupeKey())
        .isEqualTo("VEHICLE_CHANGE_REJECTED:" + rejectedChangeRequest.getId());
    assertThat(saved.get(8).getBody()).contains("Sai thông tin biển số");

    assertThat(saved.get(9).getDedupeKey()).isEqualTo("VIOLATION_CREATED:" + violationId);
    assertThat(saved.get(9).getBody())
        .contains("VP-2026-0001")
        .contains("2026-11-09")
        .contains("200.000 VNĐ")
        .contains("Gây ồn sau 23h");
  }

  @Test
  @DisplayName("createIfAbsent returns false and skips save when dedupeKey already exists")
  void createIfAbsent_whenDuplicateDedupeKey_returnsFalseWithoutSaving() {
    String dedupeKey = "INVOICE_ISSUED:" + invoice.getId();
    when(notificationRepository.existsByDedupeKey(dedupeKey)).thenReturn(true);

    boolean created =
        service.createIfAbsent(
            activeTenant, NotificationEventType.INVOICE_ISSUED, "Title", "Body", dedupeKey);

    assertThat(created).isFalse();
    verify(notificationRepository, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName(
      "getMyNotifications sanitizes invalid/unsorted sort fields and works for ACTIVE and CHECKED_OUT tenants")
  void getMyNotifications_sanitizesSortAndSupportsCheckedOutTenants() {
    Notification notification =
        Notification.builder()
            .id(UUID.randomUUID())
            .tenant(activeTenant)
            .eventType(NotificationEventType.INVOICE_ISSUED)
            .title("Phát hành hóa đơn")
            .body("Nội dung")
            .readAt(null)
            .createdAt(FIXED_NOW)
            .build();

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(notificationRepository.findByTenantWithFilters(
            eq(tenantId), eq(false), eq(null), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(notification)));

    // 1. Invalid sort property falls back to createdAt DESC without throwing
    Pageable invalidSort = PageRequest.of(1, 10, Sort.by(Sort.Order.asc("passwordHash")));
    PageResponse<TenantNotificationResponse> res1 =
        service.getMyNotifications(tenantUserId, false, null, invalidSort);
    assertThat(res1.getItems()).hasSize(1);
    assertThat(res1.getItems().getFirst().read()).isFalse();

    ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(notificationRepository)
        .findByTenantWithFilters(eq(tenantId), eq(false), eq(null), pageableCaptor.capture());
    assertThat(pageableCaptor.getValue().getPageNumber()).isEqualTo(1);
    assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(10);
    assertThat(pageableCaptor.getValue().getSort()).containsExactly(Sort.Order.desc("createdAt"));

    // 2. Null pageable uses default page 0, size 20, createdAt DESC even for CHECKED_OUT tenant
    activeTenant.setResidentStatus(ResidentStatus.CHECKED_OUT);
    when(notificationRepository.findByTenantWithFilters(
            eq(tenantId), eq(true), eq(NotificationEventType.INVOICE_DUE), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of()));
    service.getMyNotifications(tenantUserId, true, NotificationEventType.INVOICE_DUE, null);

    ArgumentCaptor<Pageable> defaultPageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(notificationRepository)
        .findByTenantWithFilters(
            eq(tenantId),
            eq(true),
            eq(NotificationEventType.INVOICE_DUE),
            defaultPageableCaptor.capture());
    assertThat(defaultPageableCaptor.getValue().getPageNumber()).isZero();
    assertThat(defaultPageableCaptor.getValue().getPageSize()).isEqualTo(20);
    assertThat(defaultPageableCaptor.getValue().getSort())
        .containsExactly(Sort.Order.desc("createdAt"));

    // 3. Whitelisted sort property is preserved
    Pageable validSort = PageRequest.of(0, 5, Sort.by(Sort.Order.asc("eventType")));
    service.getMyNotifications(tenantUserId, false, null, validSort);
    ArgumentCaptor<Pageable> validPageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(notificationRepository, org.mockito.Mockito.times(2))
        .findByTenantWithFilters(eq(tenantId), eq(false), eq(null), validPageableCaptor.capture());
    assertThat(validPageableCaptor.getAllValues().get(1).getSort())
        .containsExactly(Sort.Order.asc("eventType"));
  }

  @Test
  @DisplayName(
      "getUnreadCount, markAsRead (idempotent & owner check), and markAllAsRead support ACTIVE and CHECKED_OUT tenants")
  void readAndCountOperations_enforceOwnershipIdempotencyAndCheckedOutAccess() {
    activeTenant.setResidentStatus(ResidentStatus.CHECKED_OUT);
    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(notificationRepository.countByTenantIdAndReadAtIsNull(tenantId)).thenReturn(3L);

    UnreadNotificationCountResponse countRes = service.getUnreadCount(tenantUserId);
    assertThat(countRes.unreadCount()).isEqualTo(3L);

    UUID notifId = UUID.randomUUID();
    Notification unread =
        Notification.builder()
            .id(notifId)
            .tenant(activeTenant)
            .eventType(NotificationEventType.PAYMENT_CONFIRMED)
            .title("Xác nhận thanh toán")
            .body("OK")
            .readAt(null)
            .createdAt(FIXED_NOW.minusSeconds(60))
            .build();
    when(notificationRepository.findByIdAndTenantId(notifId, tenantId))
        .thenReturn(Optional.of(unread));
    when(notificationRepository.save(any(Notification.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    TenantNotificationResponse firstRead = service.markAsRead(tenantUserId, notifId);
    assertThat(firstRead.read()).isTrue();
    assertThat(firstRead.readAt()).isEqualTo(FIXED_NOW);
    verify(notificationRepository).save(unread);

    // Repeat markAsRead when already read preserves original readAt and does not re-save
    Instant originalReadAt = Instant.parse("2026-11-01T00:00:00Z");
    unread.setReadAt(originalReadAt);
    TenantNotificationResponse secondRead = service.markAsRead(tenantUserId, notifId);
    assertThat(secondRead.read()).isTrue();
    assertThat(secondRead.readAt()).isEqualTo(originalReadAt);
    verify(notificationRepository, org.mockito.Mockito.times(1)).save(any());

    // Owner check 404
    UUID foreignNotifId = UUID.randomUUID();
    when(notificationRepository.findByIdAndTenantId(foreignNotifId, tenantId))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.markAsRead(tenantUserId, foreignNotifId))
        .isInstanceOf(BaseAppException.class)
        .hasFieldOrPropertyWithValue("errorCode", NotificationErrorCode.NOTIFICATION_NOT_FOUND);

    // markAllAsRead
    when(notificationRepository.markAllAsReadForTenant(tenantId, FIXED_NOW)).thenReturn(2);
    MarkAllNotificationsReadResponse markAllRes = service.markAllAsRead(tenantUserId);
    assertThat(markAllRes.updatedCount()).isEqualTo(2L);

    // Missing tenant -> TENANT_NOT_FOUND
    UUID missingUserId = UUID.randomUUID();
    when(tenantRepository.findByUserId(missingUserId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getUnreadCount(missingUserId))
        .isInstanceOf(BaseAppException.class)
        .hasFieldOrPropertyWithValue("errorCode", TenantErrorCode.TENANT_NOT_FOUND);
  }
}
