package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.request.room.CreateRoomRequest;
import com.uit.dormmanagement.dtos.response.portal.RoommateSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantRoomCardResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.ContractRenewal;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Notification;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.BedStatus;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.RoomType;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.TenantErrorCode;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRenewalRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.InvoiceRepository;
import com.uit.dormmanagement.repositories.NotificationRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.UserRepository;
import com.uit.dormmanagement.support.RedisTestContainerSupport;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@Import(TenantPortalPostgresTest.TestClockConfig.class)
class TenantPortalPostgresTest {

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
    private static final Clock DEFAULT_CLOCK =
        Clock.fixed(Instant.parse("2026-11-10T01:00:00Z"), TimeConfig.DORM_ZONE); // 2026-11-10 +07

    private volatile Clock delegate = DEFAULT_CLOCK;

    void setClock(Clock clock) {
      this.delegate = clock;
    }

    void reset() {
      this.delegate = DEFAULT_CLOCK;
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
  @Autowired private TenantPortalService tenantPortalService;
  @Autowired private RoomService roomService;
  @Autowired private BedRepository bedRepository;
  @Autowired private UserRepository userRepository;
  @Autowired private TenantRepository tenantRepository;
  @Autowired private ContractRepository contractRepository;
  @Autowired private ContractRenewalRepository contractRenewalRepository;
  @Autowired private InvoiceRepository invoiceRepository;
  @Autowired private NotificationRepository notificationRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  private UUID roomId;
  private List<Bed> beds;

  @BeforeEach
  void setUp() {
    testClock.reset();
    var room =
        roomService.createRoom(
            new CreateRoomRequest(
                "P.960",
                9,
                RoomType.FOUR_BEDS,
                GenderPolicy.MALE,
                new BigDecimal("1500000"),
                List.of()));
    roomId = room.id();
    beds = bedRepository.findByRoomIdOrderByBedCodeAsc(roomId);
  }

  @AfterEach
  void tearDown() {
    testClock.reset();
    jdbcTemplate.execute(
        "TRUNCATE TABLE notifications, vehicle_change_requests, vehicles, payment_transactions, "
            + "invoices, contract_documents, contract_renewals, contracts, room_code_registry, "
            + "beds, room_amenities, rooms, staff_profiles, tenants, users CASCADE");
  }

  private Tenant createTenant(
      String suffix, String fullName, String idCard, ResidentStatus residentStatus) {
    User user =
        userRepository.saveAndFlush(
            User.builder()
                .email("portal." + suffix + "@uit.edu.vn")
                .passwordHash("hash")
                .role(UserRole.TENANT)
                .status(UserStatus.ACTIVE)
                .build());
    return tenantRepository.saveAndFlush(
        Tenant.builder()
            .user(user)
            .tenantCode("NT-PORTAL-" + suffix)
            .fullName(fullName)
            .gender(GenderPolicy.MALE)
            .idCardNumber(idCard)
            .phone("090699" + idCard.substring(6))
            .permanentAddress("Thu Duc, TP.HCM")
            .residentStatus(residentStatus)
            .build());
  }

  private Bed markBedOccupied(Bed bed) {
    bed.setStatus(BedStatus.OCCUPIED);
    return bedRepository.saveAndFlush(bed);
  }

  private Contract createContract(
      String contractCode, Tenant tenant, Bed bed, ContractStatus status, Instant checkedOutAt) {
    return contractRepository.saveAndFlush(
        Contract.builder()
            .contractCode(contractCode)
            .tenant(tenant)
            .bed(bed)
            .roomCodeSnapshot("P.960")
            .bedCodeSnapshot(bed.getBedCode())
            .startOn(LocalDate.of(2026, 9, 1))
            .originalEndOn(LocalDate.of(2027, 2, 28))
            .originalMonthlyRent(new BigDecimal("1500000"))
            .depositAmount(new BigDecimal("1500000"))
            .status(status)
            .checkedOutAt(checkedOutAt)
            .build());
  }

  private Invoice createInvoice(
      String invoiceCode,
      Contract contract,
      LocalDate billingPeriod,
      LocalDate dueOn,
      BigDecimal amount,
      InvoiceStatus status) {
    return invoiceRepository.saveAndFlush(
        Invoice.builder()
            .invoiceCode(invoiceCode)
            .contract(contract)
            .billingPeriod(billingPeriod)
            .amount(amount)
            .dueOn(dueOn)
            .status(status)
            .proofFileKey(
                status == InvoiceStatus.PENDING_CONFIRMATION
                    ? "invoices/" + invoiceCode + "/proof.png"
                    : null)
            .proofSubmittedAt(
                status == InvoiceStatus.PENDING_CONFIRMATION
                    ? Instant.parse("2026-10-20T01:00:00Z")
                    : null)
            .build());
  }

  private Notification createNotification(
      Tenant tenant, NotificationEventType eventType, String title, Instant readAt) {
    return notificationRepository.saveAndFlush(
        Notification.builder()
            .tenant(tenant)
            .eventType(eventType)
            .title(title)
            .body("Nội dung thông báo: " + title)
            .readAt(readAt)
            .build());
  }

  @Test
  @DisplayName(
      "Active tenant gets renewal-adjusted room card with ONLY active roommates (excluding self & checked-out), while checked-out tenant sees null currentRoom without leakage")
  void getRoomCard_withActiveAndCheckedOutRoommates_enforcesPrivacyAndDebtSummary() {
    Bed bedG01 = markBedOccupied(beds.get(0));
    Bed bedG02 = markBedOccupied(beds.get(1));
    Bed bedG03 = beds.get(2); // AVAILABLE because Tenant C checked out

    Tenant tenantA = createTenant("a", "Nguyễn Văn A", "079203960001", ResidentStatus.ACTIVE);
    Tenant tenantB = createTenant("b", "Trần Thị B", "079203960002", ResidentStatus.ACTIVE);
    Tenant tenantC = createTenant("c", "Lê Văn C", "079203960003", ResidentStatus.CHECKED_OUT);

    Contract contractA =
        createContract("HD-2026-9601", tenantA, bedG01, ContractStatus.ACTIVE, null);
    Contract contractB =
        createContract("HD-2026-9602", tenantB, bedG02, ContractStatus.ACTIVE, null);
    Contract contractC =
        createContract(
            "HD-2026-9603",
            tenantC,
            bedG03,
            ContractStatus.LIQUIDATED,
            Instant.parse("2026-10-15T08:00:00Z"));

    // Renewal on Tenant A contract
    contractRenewalRepository.saveAndFlush(
        ContractRenewal.builder()
            .contract(contractA)
            .sequenceNo(1)
            .signedOn(LocalDate.of(2027, 2, 1))
            .previousEndOn(LocalDate.of(2027, 2, 28))
            .effectiveFrom(LocalDate.of(2027, 3, 1))
            .newEndOn(LocalDate.of(2027, 8, 31))
            .monthlyRent(new BigDecimal("1650000"))
            .build());

    // Mixed invoices for Tenant A: overdue DEBT, in-term DEBT, past-due PENDING_CONFIRMATION, PAID
    createInvoice(
        "INV-202610-9601",
        contractA,
        LocalDate.of(2026, 10, 1),
        LocalDate.of(2026, 10, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.DEBT);
    createInvoice(
        "INV-202611-9601",
        contractA,
        LocalDate.of(2026, 11, 1),
        LocalDate.of(2026, 11, 15),
        new BigDecimal("1500000"),
        InvoiceStatus.DEBT);
    createInvoice(
        "INV-202609-9601",
        contractA,
        LocalDate.of(2026, 9, 1),
        LocalDate.of(2026, 9, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.PENDING_CONFIRMATION);
    createInvoice(
        "INV-202608-9601",
        contractA,
        LocalDate.of(2026, 8, 1),
        LocalDate.of(2026, 8, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.PAID);

    // Tenant B invoice (must not leak into Tenant A debt)
    createInvoice(
        "INV-202611-9602",
        contractB,
        LocalDate.of(2026, 11, 1),
        LocalDate.of(2026, 11, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.DEBT);

    // Tenant C invoices (CHECKED_OUT still sees own debt)
    createInvoice(
        "INV-202610-9603",
        contractC,
        LocalDate.of(2026, 10, 1),
        LocalDate.of(2026, 10, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.DEBT);
    createInvoice(
        "INV-202609-9603",
        contractC,
        LocalDate.of(2026, 9, 1),
        LocalDate.of(2026, 9, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.PENDING_CONFIRMATION);

    // Notifications: Tenant A (2 unread, 1 read), Tenant B (1 unread), Tenant C (1 unread, 1 read)
    createNotification(tenantA, NotificationEventType.INVOICE_ISSUED, "A unread 1", null);
    createNotification(tenantA, NotificationEventType.INVOICE_OVERDUE, "A unread 2", null);
    createNotification(
        tenantA,
        NotificationEventType.PAYMENT_CONFIRMED,
        "A read",
        Instant.parse("2026-10-01T00:00:00Z"));
    createNotification(tenantB, NotificationEventType.INVOICE_ISSUED, "B unread 1", null);
    createNotification(tenantC, NotificationEventType.INVOICE_OVERDUE, "C unread 1", null);
    createNotification(
        tenantC,
        NotificationEventType.PAYMENT_CONFIRMED,
        "C read",
        Instant.parse("2026-10-01T00:00:00Z"));

    // Verify Tenant A room card
    TenantRoomCardResponse cardA = tenantPortalService.getRoomCard(tenantA.getUser().getId());

    assertThat(cardA.tenantId()).isEqualTo(tenantA.getId());
    assertThat(cardA.tenantCode()).isEqualTo(tenantA.getTenantCode());
    assertThat(cardA.fullName()).isEqualTo("Nguyễn Văn A");
    assertThat(cardA.residentStatus()).isEqualTo(ResidentStatus.ACTIVE);
    assertThat(cardA.hasActiveResidency()).isTrue();
    assertThat(cardA.statusMessage()).isNull();
    assertThat(cardA.hasHistoryAccess()).isTrue();
    assertThat(cardA.unreadNotificationCount()).isEqualTo(2L);

    assertThat(cardA.currentRoom()).isNotNull();
    assertThat(cardA.currentRoom().roomId()).isEqualTo(roomId);
    assertThat(cardA.currentRoom().roomNumber()).isEqualTo("P.960");
    assertThat(cardA.currentRoom().floor()).isEqualTo(9);
    assertThat(cardA.currentRoom().genderPolicy()).isEqualTo(GenderPolicy.MALE);
    assertThat(cardA.currentRoom().totalBeds()).isEqualTo(4);
    assertThat(cardA.currentRoom().occupiedBeds()).isEqualTo(2);
    assertThat(cardA.currentRoom().bedId()).isEqualTo(bedG01.getId());
    assertThat(cardA.currentRoom().bedCode()).isEqualTo("G01");
    assertThat(cardA.currentRoom().contractId()).isEqualTo(contractA.getId());
    assertThat(cardA.currentRoom().contractCode()).isEqualTo("HD-2026-9601");
    assertThat(cardA.currentRoom().startDate()).isEqualTo(LocalDate.of(2026, 9, 1));
    assertThat(cardA.currentRoom().effectiveEndDate()).isEqualTo(LocalDate.of(2027, 8, 31));
    assertThat(cardA.currentRoom().effectiveMonthlyRent())
        .isEqualByComparingTo(new BigDecimal("1650000"));
    assertThat(cardA.currentRoom().remainingDays())
        .isEqualTo(ChronoUnit.DAYS.between(LocalDate.of(2026, 11, 10), LocalDate.of(2027, 8, 31)));

    // ONLY active roommate B (G02) - excludes self (G01) and checked-out Tenant C (G03)
    assertThat(cardA.currentRoom().roommates())
        .containsExactly(new RoommateSummaryResponse("Trần Thị B", "G02"));

    assertThat(cardA.debtSummary().debtInvoiceCount()).isEqualTo(2L);
    assertThat(cardA.debtSummary().debtAmount()).isEqualByComparingTo(new BigDecimal("3000000"));
    assertThat(cardA.debtSummary().overdueInvoiceCount()).isEqualTo(1L);
    assertThat(cardA.debtSummary().overdueAmount()).isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(cardA.debtSummary().pendingConfirmationCount()).isEqualTo(1L);
    assertThat(cardA.debtSummary().pendingConfirmationAmount())
        .isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(cardA.debtSummary().nearestDueDate()).isEqualTo(LocalDate.of(2026, 10, 5));

    // Verify Tenant C (CHECKED_OUT) sees NO current room/roommates and sees own debt + unread count
    TenantRoomCardResponse cardC = tenantPortalService.getRoomCard(tenantC.getUser().getId());

    assertThat(cardC.tenantId()).isEqualTo(tenantC.getId());
    assertThat(cardC.residentStatus()).isEqualTo(ResidentStatus.CHECKED_OUT);
    assertThat(cardC.hasActiveResidency()).isFalse();
    assertThat(cardC.currentRoom()).isNull();
    assertThat(cardC.statusMessage())
        .isEqualTo(
            "Không có hợp đồng cư trú hiện hành. Bạn vẫn có thể tra cứu hợp đồng cũ, hóa đơn và thông báo cá nhân.");
    assertThat(cardC.hasHistoryAccess()).isTrue();
    assertThat(cardC.unreadNotificationCount()).isEqualTo(1L);
    assertThat(cardC.debtSummary().debtInvoiceCount()).isEqualTo(1L);
    assertThat(cardC.debtSummary().debtAmount()).isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(cardC.debtSummary().overdueInvoiceCount()).isEqualTo(1L);
    assertThat(cardC.debtSummary().overdueAmount()).isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(cardC.debtSummary().pendingConfirmationCount()).isEqualTo(1L);
    assertThat(cardC.debtSummary().pendingConfirmationAmount())
        .isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(cardC.debtSummary().nearestDueDate()).isEqualTo(LocalDate.of(2026, 10, 5));
  }

  @Test
  @DisplayName(
      "Roommates are sorted by bedCode ASC then fullName ASC, remainingDays clamps at 0 after expiry, and missing user throws TENANT_404")
  void getRoomCard_roommateOrderingAndRemainingDaysClampAndMissingTenant() {
    Bed bedG01 = markBedOccupied(beds.get(0));
    Bed bedG02 = markBedOccupied(beds.get(1));
    Bed bedG03 = markBedOccupied(beds.get(2));

    Tenant tenantA = createTenant("ord-a", "Phạm Văn A", "079203960011", ResidentStatus.ACTIVE);
    Tenant tenantC = createTenant("ord-c", "Lê Văn C", "079203960013", ResidentStatus.ACTIVE);
    Tenant tenantB = createTenant("ord-b", "Đỗ Văn B", "079203960012", ResidentStatus.ACTIVE);

    createContract("HD-2026-9611", tenantA, bedG01, ContractStatus.ACTIVE, null);
    // Insert G03 before G02 to confirm SQL ORDER BY b.bedCode ASC
    createContract("HD-2026-9613", tenantC, bedG03, ContractStatus.ACTIVE, null);
    createContract("HD-2026-9612", tenantB, bedG02, ContractStatus.ACTIVE, null);

    TenantRoomCardResponse card = tenantPortalService.getRoomCard(tenantA.getUser().getId());
    assertThat(card.currentRoom().occupiedBeds()).isEqualTo(3);
    assertThat(card.currentRoom().roommates())
        .containsExactly(
            new RoommateSummaryResponse("Đỗ Văn B", "G02"),
            new RoommateSummaryResponse("Lê Văn C", "G03"));

    // Advance clock past originalEndOn (2027-02-28) -> remainingDays clamps to 0
    testClock.setClock(Clock.fixed(Instant.parse("2027-03-05T01:00:00Z"), TimeConfig.DORM_ZONE));
    TenantRoomCardResponse expiredCard = tenantPortalService.getRoomCard(tenantA.getUser().getId());
    assertThat(expiredCard.currentRoom().remainingDays()).isZero();

    UUID unknownUserId = UUID.randomUUID();
    assertThatThrownBy(() -> tenantPortalService.getRoomCard(unknownUserId))
        .isInstanceOf(BaseAppException.class)
        .hasFieldOrPropertyWithValue("errorCode", TenantErrorCode.TENANT_NOT_FOUND);
  }
}
