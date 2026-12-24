package com.uit.dormmanagement.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.request.contract.CheckoutContractRequest;
import com.uit.dormmanagement.dtos.request.contract.RenewContractRequest;
import com.uit.dormmanagement.dtos.request.onboarding.OnboardingRequest;
import com.uit.dormmanagement.dtos.request.room.CreateRoomRequest;
import com.uit.dormmanagement.dtos.request.vehicle.CreateVehicleChangeRequest;
import com.uit.dormmanagement.dtos.request.vehicle.IssueCardRequest;
import com.uit.dormmanagement.dtos.request.vehicle.TenantRegisterVehicleRequest;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.contract.ContractDetailResponse;
import com.uit.dormmanagement.dtos.response.invoice.InvoiceBatchIssuanceResponse;
import com.uit.dormmanagement.dtos.response.invoice.InvoiceDetailResponse;
import com.uit.dormmanagement.dtos.response.notification.InvoiceReminderRunResponse;
import com.uit.dormmanagement.dtos.response.notification.MarkAllNotificationsReadResponse;
import com.uit.dormmanagement.dtos.response.notification.TenantNotificationResponse;
import com.uit.dormmanagement.dtos.response.onboarding.OnboardingResponse;
import com.uit.dormmanagement.dtos.response.portal.RoommateSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantRoomCardResponse;
import com.uit.dormmanagement.dtos.response.room.RoomDetailResponse;
import com.uit.dormmanagement.dtos.response.vehicle.VehicleChangeRequestResponse;
import com.uit.dormmanagement.dtos.response.vehicle.VehicleResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.StaffProfile;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.BedStatus;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.RoomType;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.enums.VehicleType;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.NotificationErrorCode;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.UserRepository;
import com.uit.dormmanagement.services.ContractService;
import com.uit.dormmanagement.services.InvoiceBatchService;
import com.uit.dormmanagement.services.InvoiceReminderService;
import com.uit.dormmanagement.services.InvoiceService;
import com.uit.dormmanagement.services.NotificationService;
import com.uit.dormmanagement.services.OnboardingService;
import com.uit.dormmanagement.services.RoomService;
import com.uit.dormmanagement.services.TenantPortalService;
import com.uit.dormmanagement.services.VehicleChangeRequestService;
import com.uit.dormmanagement.services.VehicleService;
import com.uit.dormmanagement.support.InMemoryPrivateObjectStorage;
import com.uit.dormmanagement.support.RedisTestContainerSupport;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@Import(TenantPortalE2ETest.TestClockConfig.class)
@TestPropertySource(
    properties = {
      "app.vietqr.bank-bin=970405",
      "app.vietqr.bank-name=Agribank",
      "app.vietqr.account-number=000123456789",
      "app.vietqr.account-name=KTX HUB TEST",
      "app.vietqr.transfer-prefix=KTX"
    })
class TenantPortalE2ETest {

  private static final byte[] VALID_PNG_BYTES =
      new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01, 0x02, 0x03, 0x04};

  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
    registry.add("spring.flyway.enabled", () -> true);
    registry.add("spring.flyway.baseline-on-migrate", () -> false);
    registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    RedisTestContainerSupport.registerRedisProperties(registry);
  }

  @TestConfiguration
  static class TestClockConfig {
    @Bean
    @Primary
    MutableTestClock testClock() {
      return new MutableTestClock();
    }
  }

  static class MutableTestClock extends Clock {
    private volatile Clock delegate = Clock.system(TimeConfig.DORM_ZONE);

    void setDormTime(String isoOffsetDateTime) {
      this.delegate =
          Clock.fixed(OffsetDateTime.parse(isoOffsetDateTime).toInstant(), TimeConfig.DORM_ZONE);
    }

    void reset() {
      this.delegate = Clock.system(TimeConfig.DORM_ZONE);
    }

    @Override
    public ZoneId getZone() {
      return delegate.getZone();
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return delegate.withZone(zone);
    }

    @Override
    public Instant instant() {
      return delegate.instant();
    }
  }

  @Autowired private MutableTestClock testClock;
  @Autowired private RoomService roomService;
  @Autowired private OnboardingService onboardingService;
  @Autowired private ContractService contractService;
  @Autowired private InvoiceBatchService invoiceBatchService;
  @Autowired private InvoiceService invoiceService;
  @Autowired private InvoiceReminderService invoiceReminderService;
  @Autowired private VehicleService vehicleService;
  @Autowired private VehicleChangeRequestService vehicleChangeRequestService;
  @Autowired private NotificationService notificationService;
  @Autowired private TenantPortalService tenantPortalService;
  @Autowired private InMemoryPrivateObjectStorage privateObjectStorage;
  @Autowired private UserRepository userRepository;
  @Autowired private StaffProfileRepository staffProfileRepository;
  @Autowired private BedRepository bedRepository;
  @Autowired private TenantRepository tenantRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  @BeforeEach
  void setUp() {
    testClock.reset();
    privateObjectStorage.clear();
  }

  @AfterEach
  void tearDown() {
    testClock.reset();
    privateObjectStorage.clear();
    jdbcTemplate.execute(
        "TRUNCATE TABLE notifications, vehicle_change_requests, vehicles, violations, "
            + "ticket_replacement_parts, maintenance_tickets, facility_expenses, "
            + "payment_transactions, invoices, contract_documents, contract_renewals, contracts, "
            + "tenants, room_code_registry, beds, room_amenities, rooms, staff_profiles, users "
            + "CASCADE");
  }

  @Test
  @DisplayName(
      "E2E Phase 5 Module 4.10 Tenant Portal Lifecycle: FR-25 Room Card & Roommate Whitelist -> FR-27 Vehicle/Invoice/Reminder/Violation Notifications -> Cross-Tenant Isolation -> Renewal & Post-Checkout Privacy + Debt Notification Continuity")
  void testCompleteTenantPortalLifecycle() {
    // -------------------------------------------------------------------------
    // Stage 1: Day-01 Onboarding of Tenant A & Tenant B -> Room Card & INVOICE_ISSUED
    // -------------------------------------------------------------------------
    testClock.setDormTime("2026-08-01T09:00:00+07:00");

    User managerUser =
        userRepository.saveAndFlush(
            User.builder()
                .email("manager.portal.e2e@uit.edu.vn")
                .passwordHash("hashed")
                .role(UserRole.MANAGER)
                .status(UserStatus.ACTIVE)
                .build());
    staffProfileRepository.saveAndFlush(
        StaffProfile.builder()
            .user(managerUser)
            .fullName("Quản Lý Cổng Tenant")
            .phone("0901000501")
            .build());

    CreateRoomRequest createRoomRequest =
        new CreateRoomRequest(
            "P.501",
            5,
            RoomType.FOUR_BEDS,
            GenderPolicy.MALE,
            new BigDecimal("1500000"),
            List.of());
    RoomDetailResponse room = roomService.createRoom(createRoomRequest);

    List<Bed> beds = bedRepository.findByRoomIdOrderByBedCodeAsc(room.id());
    assertThat(beds).hasSize(4);

    OnboardingResponse onboardA =
        onboardingService.onboardTenant(
            buildOnboardingRequest(
                "Nguyễn Văn An",
                "079204000501",
                "0902000501",
                "an.p5@uit.edu.vn",
                beds.get(0).getId(),
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 8, 31)));
    OnboardingResponse onboardB =
        onboardingService.onboardTenant(
            buildOnboardingRequest(
                "Trần Minh Bình",
                "079204000502",
                "0902000502",
                "binh.p5@uit.edu.vn",
                beds.get(1).getId(),
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 9, 30)));

    Tenant tenantA = tenantRepository.findById(onboardA.tenant().id()).orElseThrow();
    Tenant tenantB = tenantRepository.findById(onboardB.tenant().id()).orElseThrow();
    UUID tenantAUserId = tenantA.getUser().getId();
    UUID tenantBUserId = tenantB.getUser().getId();
    UUID augInvoiceAId = onboardA.firstInvoice().id();

    // Verify strict RoommateSummaryResponse whitelist (ONLY fullName & bedCode)
    assertThat(
            Arrays.stream(RoommateSummaryResponse.class.getRecordComponents())
                .map(c -> c.getName())
                .toList())
        .containsExactly("fullName", "bedCode");

    TenantRoomCardResponse cardA = tenantPortalService.getRoomCard(tenantAUserId);
    assertThat(cardA.hasActiveResidency()).isTrue();
    assertThat(cardA.residentStatus()).isEqualTo(ResidentStatus.ACTIVE);
    assertThat(cardA.statusMessage()).isNull();
    assertThat(cardA.hasHistoryAccess()).isTrue();
    assertThat(cardA.currentRoom()).isNotNull();
    assertThat(cardA.currentRoom().roomNumber()).isEqualTo("P.501");
    assertThat(cardA.currentRoom().floor()).isEqualTo(5);
    assertThat(cardA.currentRoom().bedCode()).isEqualTo("G01");
    assertThat(cardA.currentRoom().totalBeds()).isEqualTo(4);
    assertThat(cardA.currentRoom().occupiedBeds()).isEqualTo(2);
    assertThat(cardA.currentRoom().effectiveEndDate()).isEqualTo(LocalDate.of(2026, 8, 31));
    assertThat(cardA.currentRoom().remainingDays()).isEqualTo(30L);
    assertThat(cardA.currentRoom().effectiveMonthlyRent())
        .isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(cardA.currentRoom().roommates())
        .containsExactly(new RoommateSummaryResponse("Trần Minh Bình", "G02"));
    assertThat(cardA.debtSummary().debtInvoiceCount()).isEqualTo(1L);
    assertThat(cardA.debtSummary().debtAmount()).isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(cardA.debtSummary().overdueInvoiceCount()).isZero();
    assertThat(cardA.debtSummary().pendingConfirmationCount()).isZero();
    assertThat(cardA.debtSummary().nearestDueDate()).isEqualTo(LocalDate.of(2026, 8, 5));
    assertThat(cardA.unreadNotificationCount()).isEqualTo(1L);

    PageResponse<TenantNotificationResponse> initialNotisA =
        notificationService.getMyNotifications(tenantAUserId, false, null, PageRequest.of(0, 20));
    assertThat(initialNotisA.getItems()).hasSize(1);
    assertThat(initialNotisA.getItems().get(0).eventType())
        .isEqualTo(NotificationEventType.INVOICE_ISSUED);

    // -------------------------------------------------------------------------
    // Stage 2: FR-08 / FR-27 Vehicle Registration Reject + Change Reject & Approve
    // -------------------------------------------------------------------------
    testClock.setDormTime("2026-08-02T10:00:00+07:00");
    TenantRegisterVehicleRequest bikeReq1 =
        new TenantRegisterVehicleRequest(VehicleType.BICYCLE, null, "Thống Nhất", "Đen");
    VehicleResponse pendingBike1 =
        vehicleService.registerVehicle(tenantAUserId, bikeReq1, null, null);
    vehicleService.rejectVehicle(managerUser.getId(), pendingBike1.id(), "Ảnh đăng ký chưa rõ");

    PageResponse<TenantNotificationResponse> vehicleRejectNotis =
        notificationService.getMyNotifications(
            tenantAUserId,
            false,
            NotificationEventType.VEHICLE_REGISTRATION_REJECTED,
            PageRequest.of(0, 10));
    assertThat(vehicleRejectNotis.getItems()).hasSize(1);
    assertThat(vehicleRejectNotis.getItems().get(0).body()).contains("Ảnh đăng ký chưa rõ");

    VehicleResponse pendingBike2 =
        vehicleService.registerVehicle(tenantAUserId, bikeReq1, null, null);
    IssueCardRequest cardReq = new IssueCardRequest("CARD-P5-001");
    VehicleResponse issuedBike =
        vehicleService.issueCard(managerUser.getId(), pendingBike2.id(), cardReq);

    CreateVehicleChangeRequest changeReq1 =
        new CreateVehicleChangeRequest(
            issuedBike.id(), VehicleType.ELECTRIC_BICYCLE, null, "VinFast", "Trắng");
    VehicleChangeRequestResponse pendingChange1 =
        vehicleChangeRequestService.create(tenantAUserId, changeReq1, null, null);
    vehicleChangeRequestService.reject(
        managerUser.getId(), pendingChange1.id(), "Thiếu thông tin màu xe");

    PageResponse<TenantNotificationResponse> changeRejectNotis =
        notificationService.getMyNotifications(
            tenantAUserId,
            false,
            NotificationEventType.VEHICLE_CHANGE_REJECTED,
            PageRequest.of(0, 10));
    assertThat(changeRejectNotis.getItems()).hasSize(1);
    assertThat(changeRejectNotis.getItems().get(0).body()).contains("Thiếu thông tin màu xe");

    VehicleChangeRequestResponse pendingChange2 =
        vehicleChangeRequestService.create(tenantAUserId, changeReq1, null, null);
    vehicleChangeRequestService.approve(managerUser.getId(), pendingChange2.id());

    PageResponse<TenantNotificationResponse> changeApproveNotis =
        notificationService.getMyNotifications(
            tenantAUserId,
            false,
            NotificationEventType.VEHICLE_CHANGE_APPROVED,
            PageRequest.of(0, 10));
    assertThat(changeApproveNotis.getItems()).hasSize(1);
    assertThat(changeApproveNotis.getItems().get(0).body()).contains("CARD-P5-001");

    // -------------------------------------------------------------------------
    // Stage 3: INVOICE_DUE, INVOICE_OVERDUE, Repeated Proof Rejection & Transfer Confirm
    // -------------------------------------------------------------------------
    testClock.setDormTime("2026-08-05T08:00:00+07:00");
    InvoiceReminderRunResponse dueRun1 = invoiceReminderService.generateDueAndOverdueReminders();
    assertThat(dueRun1.dueSentCount()).isEqualTo(2);
    assertThat(dueRun1.overdueSentCount()).isZero();

    InvoiceReminderRunResponse dueRun2 = invoiceReminderService.generateDueAndOverdueReminders();
    assertThat(dueRun2.dueSentCount()).isZero();
    assertThat(dueRun2.skippedDuplicateCount()).isEqualTo(2);

    testClock.setDormTime("2026-08-06T08:00:00+07:00");
    InvoiceReminderRunResponse overdueRun = invoiceReminderService.generateDueAndOverdueReminders();
    assertThat(overdueRun.overdueSentCount()).isEqualTo(2);

    TenantRoomCardResponse overdueCardA = tenantPortalService.getRoomCard(tenantAUserId);
    assertThat(overdueCardA.debtSummary().overdueInvoiceCount()).isEqualTo(1L);
    assertThat(overdueCardA.debtSummary().overdueAmount())
        .isEqualByComparingTo(new BigDecimal("1500000"));

    // Proof submit -> reject #1 -> resubmit (new clock) -> reject #2 -> resubmit -> confirm
    // transfer
    testClock.setDormTime("2026-08-06T10:00:00+07:00");
    MockMultipartFile pngProof1 =
        new MockMultipartFile("file", "bill1.png", "image/png", VALID_PNG_BYTES);
    invoiceService.submitProof(tenantAUserId, augInvoiceAId, pngProof1);

    TenantRoomCardResponse pendingCardA = tenantPortalService.getRoomCard(tenantAUserId);
    assertThat(pendingCardA.debtSummary().debtInvoiceCount()).isZero();
    assertThat(pendingCardA.debtSummary().overdueInvoiceCount()).isZero();
    assertThat(pendingCardA.debtSummary().pendingConfirmationCount()).isEqualTo(1L);
    assertThat(pendingCardA.debtSummary().pendingConfirmationAmount())
        .isEqualByComparingTo(new BigDecimal("1500000"));

    invoiceService.rejectProof(augInvoiceAId);

    testClock.setDormTime("2026-08-06T11:00:00+07:00");
    MockMultipartFile pngProof2 =
        new MockMultipartFile("file", "bill2.png", "image/png", VALID_PNG_BYTES);
    invoiceService.submitProof(tenantAUserId, augInvoiceAId, pngProof2);
    invoiceService.rejectProof(augInvoiceAId);

    PageResponse<TenantNotificationResponse> proofRejectNotis =
        notificationService.getMyNotifications(
            tenantAUserId,
            false,
            NotificationEventType.PAYMENT_PROOF_REJECTED,
            PageRequest.of(0, 10));
    assertThat(proofRejectNotis.getItems()).hasSize(2);

    testClock.setDormTime("2026-08-06T12:00:00+07:00");
    MockMultipartFile pngProof3 =
        new MockMultipartFile("file", "bill3.png", "image/png", VALID_PNG_BYTES);
    invoiceService.submitProof(tenantAUserId, augInvoiceAId, pngProof3);
    InvoiceDetailResponse paidAugA =
        invoiceService.confirmTransferPayment(managerUser.getId(), augInvoiceAId);
    assertThat(paidAugA.status()).isEqualTo(InvoiceStatus.PAID);

    PageResponse<TenantNotificationResponse> paymentConfirmedNotis =
        notificationService.getMyNotifications(
            tenantAUserId, false, NotificationEventType.PAYMENT_CONFIRMED, PageRequest.of(0, 10));
    assertThat(paymentConfirmedNotis.getItems()).hasSize(1);

    // -------------------------------------------------------------------------
    // Stage 4: Notification Read Lifecycle, Cross-Tenant 404 & VIOLATION_CREATED Hook
    // -------------------------------------------------------------------------
    UUID syntheticViolationId = UUID.randomUUID();
    notificationService.notifyViolationCreated(
        tenantA,
        syntheticViolationId,
        "VP-P5-001",
        ViolationType.NOISE,
        ViolationLevel.WARNING,
        LocalDate.of(2026, 8, 6),
        BigDecimal.ZERO,
        "Nhắc nhở giữ trật tự sau 22h");
    // Dedupe check on repeated violation hook
    notificationService.notifyViolationCreated(
        tenantA,
        syntheticViolationId,
        "VP-P5-001",
        ViolationType.NOISE,
        ViolationLevel.WARNING,
        LocalDate.of(2026, 8, 6),
        BigDecimal.ZERO,
        "Nhắc nhở giữ trật tự sau 22h");

    PageResponse<TenantNotificationResponse> violationNotis =
        notificationService.getMyNotifications(
            tenantAUserId, false, NotificationEventType.VIOLATION_CREATED, PageRequest.of(0, 10));
    assertThat(violationNotis.getItems()).hasSize(1);

    UUID firstNotiAId = violationNotis.getItems().get(0).id();
    TenantNotificationResponse markedOnce =
        notificationService.markAsRead(tenantAUserId, firstNotiAId);
    assertThat(markedOnce.read()).isTrue();
    Instant firstReadAt = markedOnce.readAt();
    assertThat(firstReadAt).isNotNull();

    // Idempotent repeat markAsRead preserves original readAt
    testClock.setDormTime("2026-08-06T13:00:00+07:00");
    TenantNotificationResponse markedTwice =
        notificationService.markAsRead(tenantAUserId, firstNotiAId);
    assertThat(markedTwice.readAt()).isEqualTo(firstReadAt);

    // Cross-tenant isolation: Tenant A cannot mark Tenant B's notification read
    UUID tenantBNotiId =
        notificationService
            .getMyNotifications(tenantBUserId, false, null, PageRequest.of(0, 10))
            .getItems()
            .get(0)
            .id();
    assertThatThrownBy(() -> notificationService.markAsRead(tenantAUserId, tenantBNotiId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(NotificationErrorCode.NOTIFICATION_NOT_FOUND);

    long tenantBUnreadBefore = notificationService.getUnreadCount(tenantBUserId).unreadCount();
    MarkAllNotificationsReadResponse markAllA = notificationService.markAllAsRead(tenantAUserId);
    assertThat(markAllA.updatedCount()).isGreaterThan(0L);
    assertThat(notificationService.getUnreadCount(tenantAUserId).unreadCount()).isZero();
    assertThat(notificationService.getUnreadCount(tenantBUserId).unreadCount())
        .isEqualTo(tenantBUnreadBefore);

    // -------------------------------------------------------------------------
    // Stage 5: Renewal Effective End Date & CHECKED_OUT Privacy + Debt Notification Continuity
    // -------------------------------------------------------------------------
    testClock.setDormTime("2026-08-20T10:00:00+07:00");
    RenewContractRequest renewReq = new RenewContractRequest(LocalDate.of(2026, 10, 31));
    contractService.renewContract(onboardA.contract().id(), renewReq, List.of());

    TenantRoomCardResponse renewedCardA = tenantPortalService.getRoomCard(tenantAUserId);
    assertThat(renewedCardA.currentRoom().effectiveEndDate()).isEqualTo(LocalDate.of(2026, 10, 31));
    assertThat(renewedCardA.currentRoom().remainingDays()).isEqualTo(72L);

    // Batch issue September invoice for Tenant A
    testClock.setDormTime("2026-08-25T08:00:00+07:00");
    InvoiceBatchIssuanceResponse sepBatch =
        invoiceBatchService.issueMonthlyBatch(LocalDate.of(2026, 9, 1));
    UUID sepInvoiceAId =
        sepBatch.issuedInvoices().stream()
            .filter(inv -> inv.tenantId().equals(tenantA.getId()))
            .findFirst()
            .orElseThrow()
            .id();

    // Checkout Tenant A while September invoice is DEBT
    testClock.setDormTime("2026-09-02T10:00:00+07:00");
    CheckoutContractRequest checkoutReq = new CheckoutContractRequest(BedStatus.AVAILABLE, true);
    contractService.terminateContract(managerUser.getId(), onboardA.contract().id(), checkoutReq);

    // Checked-out Tenant A: zero room/roommate leakage, retains debt & history access
    TenantRoomCardResponse checkedOutCardA = tenantPortalService.getRoomCard(tenantAUserId);
    assertThat(checkedOutCardA.residentStatus()).isEqualTo(ResidentStatus.CHECKED_OUT);
    assertThat(checkedOutCardA.hasActiveResidency()).isFalse();
    assertThat(checkedOutCardA.currentRoom()).isNull();
    assertThat(checkedOutCardA.hasHistoryAccess()).isTrue();
    assertThat(checkedOutCardA.statusMessage()).isNotBlank();
    assertThat(checkedOutCardA.debtSummary().debtInvoiceCount()).isEqualTo(1L);
    assertThat(checkedOutCardA.debtSummary().debtAmount())
        .isEqualByComparingTo(new BigDecimal("1500000"));

    // Tenant B no longer sees checked-out Tenant A in roommates
    TenantRoomCardResponse cardBAfterACheckout = tenantPortalService.getRoomCard(tenantBUserId);
    assertThat(cardBAfterACheckout.currentRoom().occupiedBeds()).isEqualTo(1);
    assertThat(cardBAfterACheckout.currentRoom().roommates()).isEmpty();

    // FR-27 §4: Checked-out Tenant A still receives overdue reminder & payment confirmation for
    // debt
    testClock.setDormTime("2026-09-06T08:00:00+07:00");
    InvoiceReminderRunResponse postCheckoutOverdue =
        invoiceReminderService.generateDueAndOverdueReminders();
    assertThat(postCheckoutOverdue.overdueSentCount()).isGreaterThanOrEqualTo(1);

    // Checked-out Tenant A still views contract history, invoices, vehicles & settles debt
    List<ContractDetailResponse> historyA = contractService.getMyContractHistory(tenantAUserId);
    assertThat(historyA).hasSize(1);
    List<InvoiceDetailResponse> invoicesA = invoiceService.getTenantInvoices(tenantAUserId, null);
    assertThat(invoicesA).hasSize(2);
    assertThat(vehicleService.getVehicleHistory(tenantAUserId)).isNotEmpty();

    MockMultipartFile postCheckoutProof =
        new MockMultipartFile("file", "sep-bill.png", "image/png", VALID_PNG_BYTES);
    invoiceService.submitProof(tenantAUserId, sepInvoiceAId, postCheckoutProof);
    invoiceService.confirmTransferPayment(managerUser.getId(), sepInvoiceAId);

    PageResponse<TenantNotificationResponse> allConfirmedA =
        notificationService.getMyNotifications(
            tenantAUserId, false, NotificationEventType.PAYMENT_CONFIRMED, PageRequest.of(0, 10));
    assertThat(allConfirmedA.getItems()).hasSize(2);

    MarkAllNotificationsReadResponse finalMarkAllA =
        notificationService.markAllAsRead(tenantAUserId);
    assertThat(finalMarkAllA.updatedCount()).isGreaterThan(0L);
    assertThat(notificationService.getUnreadCount(tenantAUserId).unreadCount()).isZero();
  }

  private OnboardingRequest buildOnboardingRequest(
      String fullName,
      String idCardNumber,
      String phone,
      String email,
      UUID bedId,
      LocalDate startDate,
      LocalDate endDate) {
    return OnboardingRequest.builder()
        .fullName(fullName)
        .gender(GenderPolicy.MALE)
        .idCardNumber(idCardNumber)
        .phone(phone)
        .email(email)
        .permanentAddress("Khu phố 6, Linh Trung, Thủ Đức, TP.HCM")
        .bedId(bedId)
        .startDate(startDate)
        .endDate(endDate)
        .depositAmount(new BigDecimal("1500000"))
        .build();
  }
}
