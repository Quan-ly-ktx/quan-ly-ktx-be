package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.request.room.CreateRoomRequest;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.ContractRenewal;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Notification;
import com.uit.dormmanagement.entities.StaffProfile;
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
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRenewalRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.InvoiceRepository;
import com.uit.dormmanagement.repositories.NotificationRepository;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.UserRepository;
import com.uit.dormmanagement.security.JwtService;
import com.uit.dormmanagement.services.RoomService;
import com.uit.dormmanagement.services.UserTokenInvalidationService;
import com.uit.dormmanagement.support.RedisTestContainerSupport;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@Import(TenantPortalSecurityIntegrationTest.TestClockConfig.class)
class TenantPortalSecurityIntegrationTest {

  private static final Instant DEFAULT_CLOCK_INSTANT = Instant.parse("2026-11-10T01:00:00Z");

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
    private volatile Clock delegate = Clock.fixed(DEFAULT_CLOCK_INSTANT, TimeConfig.DORM_ZONE);

    void reset() {
      this.delegate = Clock.fixed(DEFAULT_CLOCK_INSTANT, TimeConfig.DORM_ZONE);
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

  @Autowired private MockMvc mockMvc;
  @Autowired private MutableTestClock testClock;
  @Autowired private JwtService jwtService;
  @Autowired private UserTokenInvalidationService userTokenInvalidationService;
  @Autowired private RoomService roomService;
  @Autowired private BedRepository bedRepository;
  @Autowired private UserRepository userRepository;
  @Autowired private StaffProfileRepository staffProfileRepository;
  @Autowired private TenantRepository tenantRepository;
  @Autowired private ContractRepository contractRepository;
  @Autowired private ContractRenewalRepository contractRenewalRepository;
  @Autowired private InvoiceRepository invoiceRepository;
  @Autowired private NotificationRepository notificationRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  private User managerUser;
  private User technicianUser;
  private User tenantAUser;
  private User tenantBUser;
  private User tenantCUser;

  private Tenant tenantA;
  private Tenant tenantB;
  private Tenant tenantC;

  private UUID roomId;
  private Bed bedG01;
  private Contract contractA;

  private Notification tenantAUnread1;
  private Notification tenantBUnread1;
  private Notification tenantCUnread1;

  @BeforeEach
  void setUp() {
    testClock.reset();

    var roomDto =
        roomService.createRoom(
            new CreateRoomRequest(
                "P.980",
                9,
                RoomType.FOUR_BEDS,
                GenderPolicy.MALE,
                new BigDecimal("1500000"),
                List.of()));
    roomId = roomDto.id();
    List<Bed> beds = bedRepository.findByRoomIdOrderByBedCodeAsc(roomId);
    bedG01 = markBedOccupied(beds.get(0));
    Bed bedG02 = markBedOccupied(beds.get(1));
    Bed bedG03 = beds.get(2);

    managerUser = createUser("portal_sec_manager@uit.edu.vn", UserRole.MANAGER);
    staffProfileRepository.saveAndFlush(
        StaffProfile.builder()
            .user(managerUser)
            .fullName("Manager Portal Sec")
            .phone("0988980001")
            .build());

    technicianUser = createUser("portal_sec_tech@uit.edu.vn", UserRole.TECHNICIAN);
    staffProfileRepository.saveAndFlush(
        StaffProfile.builder()
            .user(technicianUser)
            .fullName("Technician Portal Sec")
            .phone("0988980002")
            .build());

    tenantAUser = createUser("portal_sec_tenant_a@uit.edu.vn", UserRole.TENANT);
    tenantA =
        createTenant(
            tenantAUser,
            "NT-PORTAL-SEC-A",
            "Nguyễn Văn A",
            "079205980001",
            "0911980001",
            ResidentStatus.ACTIVE);

    tenantBUser = createUser("portal_sec_tenant_b@uit.edu.vn", UserRole.TENANT);
    tenantB =
        createTenant(
            tenantBUser,
            "NT-PORTAL-SEC-B",
            "Trần Thị B",
            "079205980002",
            "0911980002",
            ResidentStatus.ACTIVE);

    tenantCUser = createUser("portal_sec_tenant_c@uit.edu.vn", UserRole.TENANT);
    tenantC =
        createTenant(
            tenantCUser,
            "NT-PORTAL-SEC-C",
            "Lê Văn C",
            "079205980003",
            "0911980003",
            ResidentStatus.CHECKED_OUT);

    contractA = createContract("HD-2026-9801", tenantA, bedG01, ContractStatus.ACTIVE, null);
    Contract contractB =
        createContract("HD-2026-9802", tenantB, bedG02, ContractStatus.ACTIVE, null);
    Contract contractC =
        createContract(
            "HD-2026-9803",
            tenantC,
            bedG03,
            ContractStatus.LIQUIDATED,
            Instant.parse("2026-10-15T08:00:00Z"));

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

    // Tenant A invoices: overdue DEBT, in-term DEBT, PENDING_CONFIRMATION, PAID
    createInvoice(
        "INV-202610-9801",
        contractA,
        LocalDate.of(2026, 10, 1),
        LocalDate.of(2026, 10, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.DEBT);
    createInvoice(
        "INV-202611-9801",
        contractA,
        LocalDate.of(2026, 11, 1),
        LocalDate.of(2026, 11, 15),
        new BigDecimal("1500000"),
        InvoiceStatus.DEBT);
    createInvoice(
        "INV-202609-9801",
        contractA,
        LocalDate.of(2026, 9, 1),
        LocalDate.of(2026, 9, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.PENDING_CONFIRMATION);
    createInvoice(
        "INV-202608-9801",
        contractA,
        LocalDate.of(2026, 8, 1),
        LocalDate.of(2026, 8, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.PAID);

    // Tenant B invoice
    createInvoice(
        "INV-202611-9802",
        contractB,
        LocalDate.of(2026, 11, 1),
        LocalDate.of(2026, 11, 5),
        new BigDecimal("1500000"),
        InvoiceStatus.DEBT);

    // Tenant C (CHECKED_OUT) overdue debt invoice
    createInvoice(
        "INV-202610-9803",
        contractC,
        LocalDate.of(2026, 10, 1),
        LocalDate.of(2026, 10, 5),
        new BigDecimal("1400000"),
        InvoiceStatus.DEBT);

    // Notifications: Tenant A (2 unread, 1 read), Tenant B (1 unread), Tenant C (2 unread, 1 read)
    tenantAUnread1 =
        createNotification(
            tenantA,
            NotificationEventType.INVOICE_ISSUED,
            "Hóa đơn tháng 11",
            "Phát hành hóa đơn INV-202611-9801",
            null);
    createNotification(
        tenantA,
        NotificationEventType.INVOICE_OVERDUE,
        "Hóa đơn quá hạn",
        "Hóa đơn INV-202610-9801 quá hạn",
        null);
    createNotification(
        tenantA,
        NotificationEventType.PAYMENT_CONFIRMED,
        "Thanh toán thành công",
        "Hóa đơn INV-202608-9801 đã thanh toán",
        Instant.parse("2026-10-01T00:00:00Z"));

    tenantBUnread1 =
        createNotification(
            tenantB,
            NotificationEventType.INVOICE_ISSUED,
            "Hóa đơn Tenant B",
            "Phát hành hóa đơn INV-202611-9802",
            null);

    tenantCUnread1 =
        createNotification(
            tenantC,
            NotificationEventType.INVOICE_OVERDUE,
            "Hóa đơn quá hạn hậu trả phòng",
            "Hóa đơn INV-202610-9803 còn nợ sau trả phòng",
            null);
    createNotification(
        tenantC,
        NotificationEventType.PAYMENT_PROOF_REJECTED,
        "Minh chứng bị từ chối",
        "Minh chứng cho hóa đơn INV-202610-9803 bị từ chối",
        null);
    createNotification(
        tenantC,
        NotificationEventType.PAYMENT_CONFIRMED,
        "Thanh toán cũ",
        "Hóa đơn cũ đã xác nhận",
        Instant.parse("2026-09-10T00:00:00Z"));
  }

  @AfterEach
  void tearDown() {
    testClock.reset();
    jdbcTemplate.execute(
        "TRUNCATE TABLE notifications, vehicle_change_requests, vehicles, payment_transactions, "
            + "invoices, contract_documents, contract_renewals, contracts, room_code_registry, "
            + "beds, room_amenities, rooms, staff_profiles, tenants, users CASCADE");
  }

  @Test
  @DisplayName(
      "RBAC matrix: all 5 Phase 5 endpoints enforce 401 Anonymous, 403 MANAGER, and 403 TECHNICIAN")
  void rbacMatrix_enforces401AnonymousAnd403ManagerAndTechnicianAcrossAll5Endpoints()
      throws Exception {
    UUID targetNotificationId = tenantAUnread1.getId();

    performAll5Endpoints(null, status().isUnauthorized(), targetNotificationId);
    performAll5Endpoints(tokenFor(managerUser), status().isForbidden(), targetNotificationId);
    performAll5Endpoints(tokenFor(technicianUser), status().isForbidden(), targetNotificationId);
  }

  @Test
  @DisplayName(
      "ACTIVE tenant room card returns exact room/renewal/debt/unread counts and strictly 2 roommate JSON keys (zero PII leakage)")
  void activeTenantRoomCard_returnsExactFieldsAndStrictRoommatesWhitelist() throws Exception {
    String tenantAToken = tokenFor(tenantAUser);
    long expectedRemainingDays =
        ChronoUnit.DAYS.between(LocalDate.of(2026, 11, 10), LocalDate.of(2027, 8, 31));

    String responseJson =
        mockMvc
            .perform(
                get("/api/v1/tenant/portal/room-card")
                    .header("Authorization", "Bearer " + tenantAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.httpStatus").value(200))
            .andExpect(jsonPath("$.data.tenantId").value(tenantA.getId().toString()))
            .andExpect(jsonPath("$.data.tenantCode").value("NT-PORTAL-SEC-A"))
            .andExpect(jsonPath("$.data.fullName").value("Nguyễn Văn A"))
            .andExpect(jsonPath("$.data.residentStatus").value("ACTIVE"))
            .andExpect(jsonPath("$.data.hasActiveResidency").value(true))
            .andExpect(jsonPath("$.data.statusMessage").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.data.hasHistoryAccess").value(true))
            .andExpect(jsonPath("$.data.currentRoom.roomId").value(roomId.toString()))
            .andExpect(jsonPath("$.data.currentRoom.roomNumber").value("P.980"))
            .andExpect(jsonPath("$.data.currentRoom.floor").value(9))
            .andExpect(jsonPath("$.data.currentRoom.genderPolicy").value("MALE"))
            .andExpect(jsonPath("$.data.currentRoom.totalBeds").value(4))
            .andExpect(jsonPath("$.data.currentRoom.occupiedBeds").value(2))
            .andExpect(jsonPath("$.data.currentRoom.bedId").value(bedG01.getId().toString()))
            .andExpect(jsonPath("$.data.currentRoom.bedCode").value("G01"))
            .andExpect(
                jsonPath("$.data.currentRoom.contractId").value(contractA.getId().toString()))
            .andExpect(jsonPath("$.data.currentRoom.contractCode").value("HD-2026-9801"))
            .andExpect(jsonPath("$.data.currentRoom.startDate").value("2026-09-01"))
            .andExpect(jsonPath("$.data.currentRoom.effectiveEndDate").value("2027-08-31"))
            .andExpect(jsonPath("$.data.currentRoom.remainingDays").value(expectedRemainingDays))
            .andExpect(jsonPath("$.data.currentRoom.effectiveMonthlyRent").value(1650000))
            .andExpect(jsonPath("$.data.currentRoom.roommates.length()").value(1))
            .andExpect(jsonPath("$.data.currentRoom.roommates[0].fullName").value("Trần Thị B"))
            .andExpect(jsonPath("$.data.currentRoom.roommates[0].bedCode").value("G02"))
            .andExpect(jsonPath("$.data.debtSummary.debtInvoiceCount").value(2))
            .andExpect(jsonPath("$.data.debtSummary.debtAmount").value(3000000))
            .andExpect(jsonPath("$.data.debtSummary.overdueInvoiceCount").value(1))
            .andExpect(jsonPath("$.data.debtSummary.overdueAmount").value(1500000))
            .andExpect(jsonPath("$.data.debtSummary.pendingConfirmationCount").value(1))
            .andExpect(jsonPath("$.data.debtSummary.pendingConfirmationAmount").value(1500000))
            .andExpect(jsonPath("$.data.debtSummary.nearestDueDate").value("2026-10-05"))
            .andExpect(jsonPath("$.data.unreadNotificationCount").value(2))
            .andReturn()
            .getResponse()
            .getContentAsString();

    JsonNode roommatesNode =
        jsonMapper.readTree(responseJson).path("data").path("currentRoom").path("roommates");
    assertThat(roommatesNode.isArray()).isTrue();
    assertThat(roommatesNode).hasSize(1);

    List<String> forbiddenRoommateKeys =
        List.of(
            "id",
            "tenantId",
            "tenantCode",
            "cccd",
            "idCardNumber",
            "phone",
            "email",
            "permanentAddress",
            "contractId",
            "contractCode",
            "debt",
            "debtSummary",
            "residentStatus");

    for (JsonNode roommate : roommatesNode) {
      List<String> actualKeys = new ArrayList<>();
      roommate.fieldNames().forEachRemaining(actualKeys::add);
      assertThat(actualKeys).containsExactlyInAnyOrder("fullName", "bedCode");
      for (String forbidden : forbiddenRoommateKeys) {
        assertThat(roommate.has(forbidden)).isFalse();
      }
    }

    // Ensure zero PII or other tenant identifiers leak anywhere in response
    assertThat(responseJson)
        .doesNotContain(tenantB.getId().toString())
        .doesNotContain(tenantB.getTenantCode())
        .doesNotContain(tenantB.getIdCardNumber())
        .doesNotContain(tenantB.getPhone())
        .doesNotContain("portal_sec_tenant_b@uit.edu.vn")
        .doesNotContain("HD-2026-9802")
        .doesNotContain(tenantC.getFullName())
        .doesNotContain(tenantC.getTenantCode())
        .doesNotContain(tenantC.getIdCardNumber())
        .doesNotContain(tenantC.getPhone());
  }

  @Test
  @DisplayName(
      "CHECKED_OUT tenant receives null currentRoom with zero room/roommate leakage and full notification parity")
  void checkedOutTenant_returnsNullCurrentRoomZeroLeakageAndFullNotificationAccess()
      throws Exception {
    String tenantCToken = tokenFor(tenantCUser);

    String roomCardJson =
        mockMvc
            .perform(
                get("/api/v1/tenant/portal/room-card")
                    .header("Authorization", "Bearer " + tenantCToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.httpStatus").value(200))
            .andExpect(jsonPath("$.data.tenantId").value(tenantC.getId().toString()))
            .andExpect(jsonPath("$.data.residentStatus").value("CHECKED_OUT"))
            .andExpect(jsonPath("$.data.hasActiveResidency").value(false))
            .andExpect(jsonPath("$.data.currentRoom").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.data.hasHistoryAccess").value(true))
            .andExpect(jsonPath("$.data.statusMessage").isNotEmpty())
            .andExpect(jsonPath("$.data.debtSummary.debtInvoiceCount").value(1))
            .andExpect(jsonPath("$.data.debtSummary.debtAmount").value(1400000))
            .andExpect(jsonPath("$.data.debtSummary.overdueInvoiceCount").value(1))
            .andExpect(jsonPath("$.data.debtSummary.overdueAmount").value(1400000))
            .andExpect(jsonPath("$.data.debtSummary.pendingConfirmationCount").value(0))
            .andExpect(jsonPath("$.data.debtSummary.nearestDueDate").value("2026-10-05"))
            .andExpect(jsonPath("$.data.unreadNotificationCount").value(2))
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(roomCardJson)
        .doesNotContain("P.980")
        .doesNotContain("G03")
        .doesNotContain(tenantA.getFullName())
        .doesNotContain(tenantB.getFullName());

    // 1. GET /api/v1/tenant/notifications -> 200 (all 3 own notifications + filtered)
    mockMvc
        .perform(
            get("/api/v1/tenant/notifications").header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalElements").value(3));

    mockMvc
        .perform(
            get("/api/v1/tenant/notifications")
                .param("unreadOnly", "true")
                .param("eventType", "INVOICE_OVERDUE")
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.items[0].id").value(tenantCUnread1.getId().toString()));

    // 2. GET /api/v1/tenant/notifications/unread-count -> 200 (count 2, Long for main FE
    // compatibility)
    mockMvc
        .perform(
            get("/api/v1/tenant/notifications/unread-count")
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").value(2));

    // 2b. GET /api/v1/tenant/notifications/{id} -> 200 (detail preserved from main)
    mockMvc
        .perform(
            get("/api/v1/tenant/notifications/{id}", tenantCUnread1.getId())
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(tenantCUnread1.getId().toString()));

    // 3. PATCH /api/v1/tenant/notifications/{id}/read -> 200 (and idempotent repeat)
    mockMvc
        .perform(
            patch("/api/v1/tenant/notifications/{id}/read", tenantCUnread1.getId())
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(tenantCUnread1.getId().toString()))
        .andExpect(jsonPath("$.data.read").value(true))
        .andExpect(jsonPath("$.data.readAt").value("2026-11-10T01:00:00Z"));

    mockMvc
        .perform(
            patch("/api/v1/tenant/notifications/{id}/read", tenantCUnread1.getId())
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.read").value(true))
        .andExpect(jsonPath("$.data.readAt").value("2026-11-10T01:00:00Z"));

    mockMvc
        .perform(
            get("/api/v1/tenant/notifications/unread-count")
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").value(1));

    // 4. PATCH /api/v1/tenant/notifications/read-all -> 200 (updatedCount 1 -> unreadCount 0)
    mockMvc
        .perform(
            patch("/api/v1/tenant/notifications/read-all")
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.updatedCount").value(1));

    mockMvc
        .perform(
            get("/api/v1/tenant/notifications/unread-count")
                .header("Authorization", "Bearer " + tenantCToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").value(0));
  }

  @Test
  @DisplayName(
      "Cross-tenant notification isolation returns 404 NOTIFICATION_404 and leaves target unread")
  void crossTenantNotificationIsolation_returns404AndPreservesUnreadState() throws Exception {
    String tenantAToken = tokenFor(tenantAUser);

    mockMvc
        .perform(
            patch("/api/v1/tenant/notifications/{id}/read", tenantBUnread1.getId())
                .header("Authorization", "Bearer " + tenantAToken))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.httpStatus").value(404))
        .andExpect(jsonPath("$.errorCode").value("NOTIFICATION_404"));

    Notification reloadedTenantBNotif =
        notificationRepository.findById(tenantBUnread1.getId()).orElseThrow();
    assertThat(reloadedTenantBNotif.getReadAt()).isNull();

    // Random unknown notification ID also returns 404 NOTIFICATION_404
    mockMvc
        .perform(
            patch("/api/v1/tenant/notifications/{id}/read", UUID.randomUUID())
                .header("Authorization", "Bearer " + tenantAToken))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("NOTIFICATION_404"));

    // Tenant A listing contains strictly Tenant A's 3 notifications
    String listJson =
        mockMvc
            .perform(
                get("/api/v1/tenant/notifications")
                    .header("Authorization", "Bearer " + tenantAToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(3))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(listJson).doesNotContain(tenantBUnread1.getId().toString());
  }

  @Test
  @DisplayName(
      "Sort whitelist sanitization: unknown sort field returns 200 cleanly without PropertyReferenceException")
  void sortWhitelistSanitization_unknownSortFieldReturns200Cleanly() throws Exception {
    String tenantAToken = tokenFor(tenantAUser);

    mockMvc
        .perform(
            get("/api/v1/tenant/notifications")
                .param("sort", "nonExistentField,desc")
                .header("Authorization", "Bearer " + tenantAToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.data.totalElements").value(3));

    mockMvc
        .perform(
            get("/api/v1/tenant/notifications")
                .param("sort", "eventType,asc")
                .header("Authorization", "Bearer " + tenantAToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.data.totalElements").value(3));
  }

  private void performAll5Endpoints(
      String bearerToken, ResultMatcher expectedStatus, UUID notificationId) throws Exception {
    List<MockHttpServletRequestBuilder> requests =
        List.of(
            get("/api/v1/tenant/portal/room-card"),
            get("/api/v1/tenant/notifications"),
            get("/api/v1/tenant/notifications/unread-count"),
            patch("/api/v1/tenant/notifications/{id}/read", notificationId),
            patch("/api/v1/tenant/notifications/read-all"));

    for (MockHttpServletRequestBuilder request : requests) {
      if (bearerToken != null) {
        request.header("Authorization", "Bearer " + bearerToken);
      }
      mockMvc.perform(request).andExpect(expectedStatus);
    }
  }

  private String tokenFor(User user) {
    String gen = userTokenInvalidationService.getOrCreateGeneration(user.getId());
    return jwtService.generateAccessToken(user, UUID.randomUUID().toString(), gen);
  }

  private User createUser(String email, UserRole role) {
    return userRepository.saveAndFlush(
        User.builder()
            .email(email)
            .passwordHash("hashed")
            .role(role)
            .status(UserStatus.ACTIVE)
            .build());
  }

  private Tenant createTenant(
      User user,
      String tenantCode,
      String fullName,
      String idCardNumber,
      String phone,
      ResidentStatus residentStatus) {
    return tenantRepository.saveAndFlush(
        Tenant.builder()
            .user(user)
            .tenantCode(tenantCode)
            .fullName(fullName)
            .gender(GenderPolicy.MALE)
            .idCardNumber(idCardNumber)
            .phone(phone)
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
            .roomCodeSnapshot("P.980")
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
      Tenant tenant, NotificationEventType eventType, String title, String body, Instant readAt) {
    return notificationRepository.saveAndFlush(
        Notification.builder()
            .tenant(tenant)
            .eventType(eventType)
            .title(title)
            .body(body)
            .readAt(readAt)
            .build());
  }
}
