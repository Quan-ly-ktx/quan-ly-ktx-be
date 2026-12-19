package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.request.room.CreateRoomRequest;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.notification.InvoiceReminderRunResponse;
import com.uit.dormmanagement.dtos.response.notification.MarkAllNotificationsReadResponse;
import com.uit.dormmanagement.dtos.response.notification.TenantNotificationResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Notification;
import com.uit.dormmanagement.entities.StaffProfile;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.RoomType;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.NotificationErrorCode;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.InvoiceRepository;
import com.uit.dormmanagement.repositories.NotificationRepository;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.UserRepository;
import com.uit.dormmanagement.support.InMemoryPrivateObjectStorage;
import com.uit.dormmanagement.support.RedisTestContainerSupport;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@Import(NotificationPostgresTest.TestClockConfig.class)
class NotificationPostgresTest {

  private static final byte[] VALID_PNG_BYTES =
      new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01, 0x02};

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
    private volatile Clock delegate =
        Clock.fixed(Instant.parse("2026-11-05T01:00:00Z"), TimeConfig.DORM_ZONE); // 08:00 +07

    void setClock(Clock clock) {
      this.delegate = clock;
    }

    void reset() {
      this.delegate = Clock.fixed(Instant.parse("2026-11-05T01:00:00Z"), TimeConfig.DORM_ZONE);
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
  @Autowired private NotificationService notificationService;
  @Autowired private InvoiceReminderService invoiceReminderService;
  @Autowired private InvoiceIssuanceService invoiceIssuanceService;
  @Autowired private InvoiceService invoiceService;
  @Autowired private ScheduledTaskHolder scheduledTaskHolder;
  @Autowired private RoomService roomService;
  @Autowired private BedRepository bedRepository;
  @Autowired private UserRepository userRepository;
  @Autowired private TenantRepository tenantRepository;
  @Autowired private StaffProfileRepository staffProfileRepository;
  @Autowired private ContractRepository contractRepository;
  @Autowired private InvoiceRepository invoiceRepository;
  @Autowired private NotificationRepository notificationRepository;
  @Autowired private InMemoryPrivateObjectStorage privateObjectStorage;
  @Autowired private PlatformTransactionManager transactionManager;
  @Autowired private JdbcTemplate jdbcTemplate;

  private TransactionTemplate requiredTx;
  private TransactionTemplate notSupportedTx;
  private List<Bed> beds;

  @BeforeEach
  void setUp() {
    testClock.reset();
    privateObjectStorage.clear();

    requiredTx = new TransactionTemplate(transactionManager);
    requiredTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

    notSupportedTx = new TransactionTemplate(transactionManager);
    notSupportedTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);

    var room =
        roomService.createRoom(
            new CreateRoomRequest(
                "P.950",
                9,
                RoomType.FOUR_BEDS,
                GenderPolicy.MALE,
                new BigDecimal("1500000"),
                List.of()));
    beds = bedRepository.findByRoomIdOrderByBedCodeAsc(room.id());
  }

  @AfterEach
  void tearDown() {
    testClock.reset();
    privateObjectStorage.clear();
    jdbcTemplate.execute(
        "TRUNCATE TABLE notifications, vehicle_change_requests, vehicles, payment_transactions, "
            + "invoices, contract_documents, contract_renewals, contracts, room_code_registry, "
            + "beds, room_amenities, rooms, staff_profiles, tenants, users CASCADE");
  }

  private Tenant createTenant(String suffix, String idCard, ResidentStatus residentStatus) {
    User user =
        userRepository.saveAndFlush(
            User.builder()
                .email("notif." + suffix + "@uit.edu.vn")
                .passwordHash("hash")
                .role(UserRole.TENANT)
                .status(UserStatus.ACTIVE)
                .build());
    return tenantRepository.saveAndFlush(
        Tenant.builder()
            .user(user)
            .tenantCode("NT-NOTIF-" + suffix)
            .fullName("Nguyen Notif " + suffix)
            .gender(GenderPolicy.MALE)
            .idCardNumber(idCard)
            .phone("090599" + idCard.substring(6))
            .permanentAddress("Thu Duc, TP.HCM")
            .residentStatus(residentStatus)
            .build());
  }

  private StaffProfile createManagerStaff(String suffix) {
    User managerUser =
        userRepository.saveAndFlush(
            User.builder()
                .email("mgr." + suffix + "@uit.edu.vn")
                .passwordHash("hash")
                .role(UserRole.MANAGER)
                .status(UserStatus.ACTIVE)
                .build());
    return staffProfileRepository.saveAndFlush(
        StaffProfile.builder()
            .user(managerUser)
            .fullName("Manager " + suffix)
            .phone("0908000111")
            .build());
  }

  private Contract createContract(
      String contractCode, Tenant tenant, Bed bed, ContractStatus status, Instant checkedOutAt) {
    return contractRepository.saveAndFlush(
        Contract.builder()
            .contractCode(contractCode)
            .tenant(tenant)
            .bed(bed)
            .roomCodeSnapshot("P.950")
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
      InvoiceStatus status) {
    return invoiceRepository.saveAndFlush(
        Invoice.builder()
            .invoiceCode(invoiceCode)
            .contract(contract)
            .billingPeriod(billingPeriod)
            .amount(new BigDecimal("1500000"))
            .dueOn(dueOn)
            .status(status)
            .proofFileKey(
                status == InvoiceStatus.PENDING_CONFIRMATION
                    ? "invoices/" + invoiceCode + "/proof.png"
                    : null)
            .proofSubmittedAt(
                status == InvoiceStatus.PENDING_CONFIRMATION
                    ? Instant.parse("2026-11-02T01:00:00Z")
                    : null)
            .build());
  }

  @Test
  @DisplayName(
      "Concurrent CyclicBarrier(2) reminder invocations create exact 1 notification per invoice with zero 25P02 aborts and register 08:00 cron")
  void concurrentReminderInvocation_createsSingleNotificationWithZero25P02Aborts()
      throws Exception {
    Tenant tenant1 = createTenant("conc1", "079203950001", ResidentStatus.ACTIVE);
    Tenant tenant2 = createTenant("conc2", "079203950002", ResidentStatus.ACTIVE);
    Contract contract1 =
        createContract("HD-2026-9501", tenant1, beds.get(0), ContractStatus.ACTIVE, null);
    Contract contract2 =
        createContract("HD-2026-9502", tenant2, beds.get(1), ContractStatus.ACTIVE, null);

    Invoice dueToday =
        createInvoice(
            "INV-202611-HD-9501",
            contract1,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 5),
            InvoiceStatus.DEBT);
    Invoice overdue =
        createInvoice(
            "INV-202610-HD-9502",
            contract2,
            LocalDate.of(2026, 10, 1),
            LocalDate.of(2026, 10, 5),
            InvoiceStatus.DEBT);

    CyclicBarrier barrier = new CyclicBarrier(2);
    ExecutorService executor = Executors.newFixedThreadPool(2);

    try {
      Future<InvoiceReminderRunResponse> f1 =
          executor.submit(
              () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return invoiceReminderService.generateDueAndOverdueReminders();
              });
      Future<InvoiceReminderRunResponse> f2 =
          executor.submit(
              () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return invoiceReminderService.generateDueAndOverdueReminders();
              });

      InvoiceReminderRunResponse r1 = f1.get(15, TimeUnit.SECONDS);
      InvoiceReminderRunResponse r2 = f2.get(15, TimeUnit.SECONDS);

      assertThat(r1.candidateCount()).isEqualTo(2);
      assertThat(r2.candidateCount()).isEqualTo(2);
      assertThat(r1.dueSentCount() + r2.dueSentCount()).isEqualTo(1);
      assertThat(r1.overdueSentCount() + r2.overdueSentCount()).isEqualTo(1);

      List<Notification> tenant1Notifs = notificationRepository.findByTenantId(tenant1.getId());
      List<Notification> tenant2Notifs = notificationRepository.findByTenantId(tenant2.getId());
      assertThat(tenant1Notifs).hasSize(1);
      assertThat(tenant1Notifs.getFirst().getEventType())
          .isEqualTo(NotificationEventType.INVOICE_DUE);
      assertThat(tenant1Notifs.getFirst().getDedupeKey())
          .isEqualTo("INVOICE_DUE:" + dueToday.getId() + ":2026-11-05");

      assertThat(tenant2Notifs).hasSize(1);
      assertThat(tenant2Notifs.getFirst().getEventType())
          .isEqualTo(NotificationEventType.INVOICE_OVERDUE);
      assertThat(tenant2Notifs.getFirst().getDedupeKey())
          .isEqualTo("INVOICE_OVERDUE:" + overdue.getId());
    } finally {
      executor.shutdownNow();
      executor.awaitTermination(5, TimeUnit.SECONDS);
    }

    boolean has8AmCron =
        scheduledTaskHolder.getScheduledTasks().stream()
            .map(task -> task.getTask())
            .filter(CronTask.class::isInstance)
            .map(CronTask.class::cast)
            .anyMatch(
                cronTask ->
                    cronTask.getExpression().equals("0 0 8 * * *")
                        && cronTask.toString().contains("InvoiceReminderScheduler"));
    assertThat(has8AmCron).isTrue();
  }

  @Test
  @DisplayName(
      "Reminders emit INVOICE_DUE and INVOICE_OVERDUE for ACTIVE & CHECKED_OUT tenants, skip PENDING_CONFIRMATION/PAID/future DEBT, and stay idempotent")
  void reminders_emitDueAndOverdueForActiveAndCheckedOut_andSkipNonDebtOrFuture() {
    Tenant activeTenant = createTenant("due1", "079203950011", ResidentStatus.ACTIVE);
    Tenant checkedOutTenant = createTenant("ovd2", "079203950012", ResidentStatus.CHECKED_OUT);
    Tenant pendingTenant = createTenant("pend3", "079203950013", ResidentStatus.ACTIVE);
    Tenant paidTenant = createTenant("paid4", "079203950014", ResidentStatus.ACTIVE);

    Contract c1 =
        createContract("HD-2026-9511", activeTenant, beds.get(0), ContractStatus.ACTIVE, null);
    Contract c2 =
        createContract(
            "HD-2026-9512",
            checkedOutTenant,
            beds.get(1),
            ContractStatus.LIQUIDATED,
            Instant.parse("2026-10-20T09:00:00Z"));
    Contract c3 =
        createContract("HD-2026-9513", pendingTenant, beds.get(2), ContractStatus.ACTIVE, null);
    Contract c4 =
        createContract("HD-2026-9514", paidTenant, beds.get(3), ContractStatus.ACTIVE, null);

    // Due today (2026-11-05)
    createInvoice(
        "INV-202611-HD-9511",
        c1,
        LocalDate.of(2026, 11, 1),
        LocalDate.of(2026, 11, 5),
        InvoiceStatus.DEBT);
    // Future due (2026-12-05) -> excluded
    createInvoice(
        "INV-202612-HD-9511",
        c1,
        LocalDate.of(2026, 12, 1),
        LocalDate.of(2026, 12, 5),
        InvoiceStatus.DEBT);
    // Checked-out overdue DEBT -> included
    createInvoice(
        "INV-202610-HD-9512",
        c2,
        LocalDate.of(2026, 10, 1),
        LocalDate.of(2026, 10, 5),
        InvoiceStatus.DEBT);
    // PENDING_CONFIRMATION past due -> excluded
    createInvoice(
        "INV-202610-HD-9513",
        c3,
        LocalDate.of(2026, 10, 1),
        LocalDate.of(2026, 10, 5),
        InvoiceStatus.PENDING_CONFIRMATION);
    // PAID past due -> excluded
    createInvoice(
        "INV-202610-HD-9514",
        c4,
        LocalDate.of(2026, 10, 1),
        LocalDate.of(2026, 10, 5),
        InvoiceStatus.PAID);

    InvoiceReminderRunResponse firstRun = invoiceReminderService.generateDueAndOverdueReminders();
    assertThat(firstRun.asOfDate()).isEqualTo(LocalDate.of(2026, 11, 5));
    assertThat(firstRun.candidateCount()).isEqualTo(2);
    assertThat(firstRun.dueSentCount()).isEqualTo(1);
    assertThat(firstRun.overdueSentCount()).isEqualTo(1);
    assertThat(firstRun.skippedDuplicateCount()).isZero();

    assertThat(notificationRepository.findByTenantId(pendingTenant.getId())).isEmpty();
    assertThat(notificationRepository.findByTenantId(paidTenant.getId())).isEmpty();
    assertThat(notificationRepository.findByTenantId(checkedOutTenant.getId()))
        .singleElement()
        .satisfies(
            n -> assertThat(n.getEventType()).isEqualTo(NotificationEventType.INVOICE_OVERDUE));

    // Immediate repeat run is idempotent
    InvoiceReminderRunResponse repeatRun = invoiceReminderService.generateDueAndOverdueReminders();
    assertThat(repeatRun.candidateCount()).isEqualTo(2);
    assertThat(repeatRun.dueSentCount()).isZero();
    assertThat(repeatRun.overdueSentCount()).isZero();
    assertThat(repeatRun.skippedDuplicateCount()).isEqualTo(2);

    // Next day (2026-11-06): dueToday invoice becomes overdue and gets INVOICE_OVERDUE once
    testClock.setClock(Clock.fixed(Instant.parse("2026-11-06T01:00:00Z"), TimeConfig.DORM_ZONE));
    InvoiceReminderRunResponse nextDayRun = invoiceReminderService.generateDueAndOverdueReminders();
    assertThat(nextDayRun.asOfDate()).isEqualTo(LocalDate.of(2026, 11, 6));
    assertThat(nextDayRun.overdueSentCount()).isEqualTo(1);
    assertThat(nextDayRun.skippedDuplicateCount()).isEqualTo(1);
    assertThat(notificationRepository.findByTenantId(activeTenant.getId())).hasSize(2);
  }

  @Test
  @DisplayName(
      "Repeated submitProof -> rejectProof with clock advance creates 2 distinct PAYMENT_PROOF_REJECTED notifications")
  void repeatedProofRejection_createsDistinctNotifications() {
    Tenant tenant = createTenant("proof", "079203950021", ResidentStatus.ACTIVE);
    Contract contract =
        createContract("HD-2026-9521", tenant, beds.get(0), ContractStatus.ACTIVE, null);
    Invoice invoice =
        createInvoice(
            "INV-202611-HD-9521",
            contract,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 5),
            InvoiceStatus.DEBT);

    MockMultipartFile png1 =
        new MockMultipartFile("file", "proof1.png", "image/png", VALID_PNG_BYTES);
    MockMultipartFile png2 =
        new MockMultipartFile("file", "proof2.png", "image/png", VALID_PNG_BYTES);

    Instant submitTime1 = Instant.parse("2026-11-05T01:00:00Z");
    testClock.setClock(Clock.fixed(submitTime1, TimeConfig.DORM_ZONE));
    invoiceService.submitProof(tenant.getUser().getId(), invoice.getId(), png1);
    invoiceService.rejectProof(invoice.getId());

    Instant submitTime2 = Instant.parse("2026-11-05T02:30:00Z");
    testClock.setClock(Clock.fixed(submitTime2, TimeConfig.DORM_ZONE));
    invoiceService.submitProof(tenant.getUser().getId(), invoice.getId(), png2);
    invoiceService.rejectProof(invoice.getId());

    List<Notification> notifications =
        notificationRepository.findByTenantIdOrderByCreatedAtDesc(tenant.getId());
    assertThat(notifications).hasSize(2);
    assertThat(notifications)
        .allMatch(n -> n.getEventType() == NotificationEventType.PAYMENT_PROOF_REJECTED);
    assertThat(notifications)
        .extracting(Notification::getDedupeKey)
        .containsExactlyInAnyOrder(
            "PAYMENT_PROOF_REJECTED:" + invoice.getId() + ":" + submitTime1.toEpochMilli(),
            "PAYMENT_PROOF_REJECTED:" + invoice.getId() + ":" + submitTime2.toEpochMilli());
  }

  @Test
  @DisplayName("Business transaction rollback leaves zero phantom notifications")
  void businessTransactionRollback_leavesZeroPhantomNotifications() {
    Tenant tenant = createTenant("rollback", "079203950031", ResidentStatus.ACTIVE);
    Contract contract =
        createContract("HD-2026-9531", tenant, beds.get(0), ContractStatus.ACTIVE, null);
    StaffProfile managerStaff = createManagerStaff("rb");

    // 1. Rollback invoice issuance -> 0 invoices, 0 notifications
    requiredTx.executeWithoutResult(
        status -> {
          Contract reloaded = contractRepository.findById(contract.getId()).orElseThrow();
          invoiceIssuanceService.issueMonthlyInvoiceIfAbsent(
              reloaded, LocalDate.of(2026, 11, 1), new BigDecimal("1500000"));
          assertThat(notificationRepository.count()).isEqualTo(1L);
          status.setRollbackOnly();
        });

    notSupportedTx.executeWithoutResult(
        status -> {
          assertThat(invoiceRepository.count()).isZero();
          assertThat(notificationRepository.count()).isZero();
        });

    // 2. Rollback cash payment confirmation -> invoice remains DEBT, 0 payment notifications
    Invoice debtInvoice =
        createInvoice(
            "INV-202611-HD-9531",
            contract,
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 5),
            InvoiceStatus.DEBT);

    requiredTx.executeWithoutResult(
        status -> {
          invoiceService.confirmCashPayment(managerStaff.getUser().getId(), debtInvoice.getId());
          assertThat(notificationRepository.count()).isEqualTo(1L);
          status.setRollbackOnly();
        });

    notSupportedTx.executeWithoutResult(
        status -> {
          assertThat(notificationRepository.count()).isZero();
          assertThat(invoiceRepository.findById(debtInvoice.getId()).orElseThrow().getStatus())
              .isEqualTo(InvoiceStatus.DEBT);
        });
  }

  @Test
  @DisplayName(
      "markAsRead enforces cross-tenant 404 & idempotency; markAllAsRead updates only target tenant; getMyNotifications handles filters & invalid sort for ACTIVE & CHECKED_OUT")
  void tenantNotificationQueriesAndReadMutations_enforceIsolationAndIdempotency() {
    Tenant activeTenant = createTenant("t1", "079203950041", ResidentStatus.ACTIVE);
    Tenant checkedOutTenant = createTenant("t2", "079203950042", ResidentStatus.CHECKED_OUT);
    Contract contract1 =
        createContract("HD-2026-9541", activeTenant, beds.get(0), ContractStatus.ACTIVE, null);

    Invoice issued =
        invoiceIssuanceService.issueMonthlyInvoiceIfAbsent(
            contract1, LocalDate.of(2026, 11, 1), new BigDecimal("1500000"));
    assertThat(issued).isNotNull();

    notificationService.notifyViolationCreated(
        activeTenant,
        UUID.randomUUID(),
        "VP-2026-9541",
        ViolationType.NOISE,
        ViolationLevel.WARNING,
        LocalDate.of(2026, 11, 4),
        BigDecimal.ZERO,
        "Nhắc nhở giữ trật tự");

    notificationService.notifyViolationCreated(
        checkedOutTenant,
        UUID.randomUUID(),
        "VP-2026-9542",
        ViolationType.HYGIENE,
        ViolationLevel.REMINDER,
        LocalDate.of(2026, 11, 4),
        BigDecimal.ZERO,
        null);

    UUID activeUserId = activeTenant.getUser().getId();
    UUID checkedOutUserId = checkedOutTenant.getUser().getId();

    assertThat(notificationService.getUnreadCount(activeUserId).unreadCount()).isEqualTo(2L);
    assertThat(notificationService.getUnreadCount(checkedOutUserId).unreadCount()).isEqualTo(1L);

    // Invalid sort field safely falls back to createdAt DESC without throwing
    PageResponse<TenantNotificationResponse> pageInvalidSort =
        notificationService.getMyNotifications(
            activeUserId,
            false,
            null,
            PageRequest.of(0, 10, Sort.by(Sort.Order.asc("nonExistentColumn"))));
    assertThat(pageInvalidSort.getItems()).hasSize(2);

    UUID firstNotifId = pageInvalidSort.getItems().getFirst().id();

    // Cross-tenant markAsRead returns 404 NOTIFICATION_NOT_FOUND
    assertThatThrownBy(() -> notificationService.markAsRead(checkedOutUserId, firstNotifId))
        .isInstanceOf(BaseAppException.class)
        .hasFieldOrPropertyWithValue("errorCode", NotificationErrorCode.NOTIFICATION_NOT_FOUND);

    // Idempotent markAsRead preserves original readAt
    Instant readAt1 = Instant.parse("2026-11-05T03:00:00Z");
    testClock.setClock(Clock.fixed(readAt1, TimeConfig.DORM_ZONE));
    TenantNotificationResponse firstRead =
        notificationService.markAsRead(activeUserId, firstNotifId);
    assertThat(firstRead.read()).isTrue();
    assertThat(firstRead.readAt()).isEqualTo(readAt1);

    testClock.setClock(Clock.fixed(Instant.parse("2026-11-05T04:00:00Z"), TimeConfig.DORM_ZONE));
    TenantNotificationResponse secondRead =
        notificationService.markAsRead(activeUserId, firstNotifId);
    assertThat(secondRead.readAt()).isEqualTo(readAt1);

    // unreadOnly filter returns 1 remaining unread notification for activeTenant
    PageResponse<TenantNotificationResponse> unreadOnlyPage =
        notificationService.getMyNotifications(activeUserId, true, null, PageRequest.of(0, 10));
    assertThat(unreadOnlyPage.getItems()).hasSize(1);

    // markAllAsRead updates only activeTenant's remaining 1 unread notification, leaving
    // checkedOutTenant untouched
    MarkAllNotificationsReadResponse markAllActive =
        notificationService.markAllAsRead(activeUserId);
    assertThat(markAllActive.updatedCount()).isEqualTo(1L);
    assertThat(notificationService.getUnreadCount(activeUserId).unreadCount()).isZero();
    assertThat(notificationService.getUnreadCount(checkedOutUserId).unreadCount()).isEqualTo(1L);

    // CHECKED_OUT tenant can read and markAllAsRead its own notification
    PageResponse<TenantNotificationResponse> checkedOutPage =
        notificationService.getMyNotifications(
            checkedOutUserId, true, NotificationEventType.VIOLATION_CREATED, PageRequest.of(0, 10));
    assertThat(checkedOutPage.getItems()).hasSize(1);
    assertThat(notificationService.markAllAsRead(checkedOutUserId).updatedCount()).isEqualTo(1L);
    assertThat(notificationService.getUnreadCount(checkedOutUserId).unreadCount()).isZero();
  }
}
