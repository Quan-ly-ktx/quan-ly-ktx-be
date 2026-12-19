package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.response.portal.RoommateSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantDebtSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantRoomCardResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.ContractRenewal;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Room;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.BedStatus;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.ResidentStatus;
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
import com.uit.dormmanagement.services.impl.TenantPortalServiceImpl;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TenantPortalServiceImplTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-11-10T01:00:00Z"); // 2026-11-10 +07
  private static final LocalDate FIXED_TODAY = LocalDate.of(2026, 11, 10);

  @Mock private TenantRepository tenantRepository;
  @Mock private ContractRepository contractRepository;
  @Mock private ContractRenewalRepository contractRenewalRepository;
  @Mock private BedRepository bedRepository;
  @Mock private InvoiceRepository invoiceRepository;
  @Mock private NotificationRepository notificationRepository;

  private TenantPortalServiceImpl service;

  private UUID tenantUserId;
  private UUID tenantId;
  private Tenant activeTenant;
  private Room room;
  private Bed bedG01;
  private Contract activeContract;

  @BeforeEach
  void setUp() {
    service =
        new TenantPortalServiceImpl(
            Clock.fixed(FIXED_NOW, TimeConfig.DORM_ZONE),
            tenantRepository,
            contractRepository,
            contractRenewalRepository,
            bedRepository,
            invoiceRepository,
            notificationRepository);

    tenantUserId = UUID.randomUUID();
    tenantId = UUID.randomUUID();
    User user =
        User.builder()
            .id(tenantUserId)
            .email("tenant.a@uit.edu.vn")
            .passwordHash("hash")
            .role(UserRole.TENANT)
            .status(UserStatus.ACTIVE)
            .build();
    activeTenant =
        Tenant.builder()
            .id(tenantId)
            .user(user)
            .tenantCode("NT-2026-0001")
            .fullName("Nguyễn Văn A")
            .gender(GenderPolicy.MALE)
            .idCardNumber("079203000001")
            .phone("0901000001")
            .permanentAddress("TP.HCM")
            .residentStatus(ResidentStatus.ACTIVE)
            .build();

    room =
        Room.builder()
            .id(UUID.randomUUID())
            .roomNumber("P.301")
            .floor(3)
            .genderPolicy(GenderPolicy.MALE)
            .totalBeds((short) 4)
            .basePrice(new BigDecimal("1500000"))
            .build();

    bedG01 =
        Bed.builder()
            .id(UUID.randomUUID())
            .room(room)
            .bedCode("G01")
            .slotKey("P.301-G01")
            .status(BedStatus.OCCUPIED)
            .build();

    activeContract =
        Contract.builder()
            .id(UUID.randomUUID())
            .contractCode("HD-2026-0001")
            .tenant(activeTenant)
            .bed(bedG01)
            .roomCodeSnapshot("P.301")
            .bedCodeSnapshot("G01")
            .startOn(LocalDate.of(2026, 9, 1))
            .originalEndOn(LocalDate.of(2027, 2, 28))
            .originalMonthlyRent(new BigDecimal("1500000"))
            .depositAmount(new BigDecimal("1500000"))
            .status(ContractStatus.ACTIVE)
            .build();
  }

  @Test
  @DisplayName(
      "ACTIVE tenant with renewals returns latest renewal dates/rent, remainingDays, occupiedBeds, and privacy-whitelisted roommates")
  void getRoomCard_activeTenantWithRenewals_returnsEffectiveRoomCardAndFilteredRoommates() {
    ContractRenewal latestRenewal =
        ContractRenewal.builder()
            .id(UUID.randomUUID())
            .contract(activeContract)
            .sequenceNo(2)
            .signedOn(LocalDate.of(2027, 5, 1))
            .previousEndOn(LocalDate.of(2027, 5, 31))
            .effectiveFrom(LocalDate.of(2027, 6, 1))
            .newEndOn(LocalDate.of(2027, 8, 31))
            .monthlyRent(new BigDecimal("1650000"))
            .build();
    ContractRenewal earlierRenewal =
        ContractRenewal.builder()
            .id(UUID.randomUUID())
            .contract(activeContract)
            .sequenceNo(1)
            .signedOn(LocalDate.of(2027, 2, 1))
            .previousEndOn(LocalDate.of(2027, 2, 28))
            .effectiveFrom(LocalDate.of(2027, 3, 1))
            .newEndOn(LocalDate.of(2027, 5, 31))
            .monthlyRent(new BigDecimal("1600000"))
            .build();

    Tenant roommateB =
        Tenant.builder()
            .id(UUID.randomUUID())
            .tenantCode("NT-2026-0002")
            .fullName("Trần Văn B")
            .idCardNumber("079203000002")
            .phone("0901000002")
            .permanentAddress("Hà Nội")
            .residentStatus(ResidentStatus.ACTIVE)
            .build();
    Bed bedG02 =
        Bed.builder()
            .id(UUID.randomUUID())
            .room(room)
            .bedCode("G02")
            .slotKey("P.301-G02")
            .status(BedStatus.OCCUPIED)
            .build();
    Contract contractB =
        Contract.builder()
            .id(UUID.randomUUID())
            .contractCode("HD-2026-0002")
            .tenant(roommateB)
            .bed(bedG02)
            .status(ContractStatus.ACTIVE)
            .build();

    Tenant roommateC =
        Tenant.builder()
            .id(UUID.randomUUID())
            .tenantCode("NT-2026-0003")
            .fullName("Lê Văn C")
            .idCardNumber("079203000003")
            .phone("0901000003")
            .permanentAddress("Đà Nẵng")
            .residentStatus(ResidentStatus.ACTIVE)
            .build();
    Bed bedG03 =
        Bed.builder()
            .id(UUID.randomUUID())
            .room(room)
            .bedCode("G03")
            .slotKey("P.301-G03")
            .status(BedStatus.OCCUPIED)
            .build();
    Contract contractC =
        Contract.builder()
            .id(UUID.randomUUID())
            .contractCode("HD-2026-0003")
            .tenant(roommateC)
            .bed(bedG03)
            .status(ContractStatus.ACTIVE)
            .build();

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId))
        .thenReturn(List.of());
    when(notificationRepository.countByTenantIdAndReadAtIsNull(tenantId)).thenReturn(4L);
    when(contractRepository.findActiveContractWithBedAndRoomByTenantId(tenantId))
        .thenReturn(Optional.of(activeContract));
    when(contractRenewalRepository.findByContractIdOrderBySequenceNoDesc(activeContract.getId()))
        .thenReturn(List.of(latestRenewal, earlierRenewal));
    when(bedRepository.countByRoomIdAndStatus(room.getId(), BedStatus.OCCUPIED)).thenReturn(3L);
    when(contractRepository.findActiveRoommateContracts(room.getId(), tenantId))
        .thenReturn(List.of(contractB, contractC));

    TenantRoomCardResponse card = service.getRoomCard(tenantUserId);

    assertThat(card.tenantId()).isEqualTo(tenantId);
    assertThat(card.tenantCode()).isEqualTo("NT-2026-0001");
    assertThat(card.fullName()).isEqualTo("Nguyễn Văn A");
    assertThat(card.residentStatus()).isEqualTo(ResidentStatus.ACTIVE);
    assertThat(card.hasActiveResidency()).isTrue();
    assertThat(card.statusMessage()).isNull();
    assertThat(card.hasHistoryAccess()).isTrue();
    assertThat(card.unreadNotificationCount()).isEqualTo(4L);

    assertThat(card.currentRoom()).isNotNull();
    assertThat(card.currentRoom().roomId()).isEqualTo(room.getId());
    assertThat(card.currentRoom().roomNumber()).isEqualTo("P.301");
    assertThat(card.currentRoom().floor()).isEqualTo(3);
    assertThat(card.currentRoom().genderPolicy()).isEqualTo(GenderPolicy.MALE);
    assertThat(card.currentRoom().totalBeds()).isEqualTo(4);
    assertThat(card.currentRoom().occupiedBeds()).isEqualTo(3);
    assertThat(card.currentRoom().bedId()).isEqualTo(bedG01.getId());
    assertThat(card.currentRoom().bedCode()).isEqualTo("G01");
    assertThat(card.currentRoom().contractId()).isEqualTo(activeContract.getId());
    assertThat(card.currentRoom().contractCode()).isEqualTo("HD-2026-0001");
    assertThat(card.currentRoom().startDate()).isEqualTo(LocalDate.of(2026, 9, 1));
    assertThat(card.currentRoom().effectiveEndDate()).isEqualTo(LocalDate.of(2027, 8, 31));
    assertThat(card.currentRoom().effectiveMonthlyRent())
        .isEqualByComparingTo(new BigDecimal("1650000"));
    assertThat(card.currentRoom().remainingDays())
        .isEqualTo(ChronoUnit.DAYS.between(FIXED_TODAY, LocalDate.of(2027, 8, 31)));

    assertThat(card.currentRoom().roommates())
        .containsExactly(
            new RoommateSummaryResponse("Trần Văn B", "G02"),
            new RoommateSummaryResponse("Lê Văn C", "G03"));

    // Enforce strict FR-25 privacy whitelist on RoommateSummaryResponse schema
    assertThat(RoommateSummaryResponse.class.getRecordComponents())
        .extracting(RecordComponent::getName)
        .containsExactly("fullName", "bedCode");
  }

  @Test
  @DisplayName("ACTIVE tenant without renewals uses original contract end date and rent")
  void getRoomCard_activeTenantWithoutRenewals_usesOriginalContractValues() {
    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId))
        .thenReturn(List.of());
    when(notificationRepository.countByTenantIdAndReadAtIsNull(tenantId)).thenReturn(0L);
    when(contractRepository.findActiveContractWithBedAndRoomByTenantId(tenantId))
        .thenReturn(Optional.of(activeContract));
    when(contractRenewalRepository.findByContractIdOrderBySequenceNoDesc(activeContract.getId()))
        .thenReturn(List.of());
    when(bedRepository.countByRoomIdAndStatus(room.getId(), BedStatus.OCCUPIED)).thenReturn(1L);
    when(contractRepository.findActiveRoommateContracts(room.getId(), tenantId))
        .thenReturn(List.of());

    TenantRoomCardResponse card = service.getRoomCard(tenantUserId);

    assertThat(card.hasActiveResidency()).isTrue();
    assertThat(card.currentRoom().effectiveEndDate()).isEqualTo(LocalDate.of(2027, 2, 28));
    assertThat(card.currentRoom().effectiveMonthlyRent())
        .isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(card.currentRoom().remainingDays())
        .isEqualTo(ChronoUnit.DAYS.between(FIXED_TODAY, LocalDate.of(2027, 2, 28)));
    assertThat(card.currentRoom().roommates()).isEmpty();
  }

  @Test
  @DisplayName("ACTIVE contract past effectiveEndDate clamps remainingDays to 0 and never negative")
  void getRoomCard_activeContractPastEffectiveEndDate_returnsZeroRemainingDays() {
    Clock pastExpiryClock =
        Clock.fixed(Instant.parse("2027-03-10T01:00:00Z"), TimeConfig.DORM_ZONE);
    TenantPortalServiceImpl expiredService =
        new TenantPortalServiceImpl(
            pastExpiryClock,
            tenantRepository,
            contractRepository,
            contractRenewalRepository,
            bedRepository,
            invoiceRepository,
            notificationRepository);

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId))
        .thenReturn(List.of());
    when(notificationRepository.countByTenantIdAndReadAtIsNull(tenantId)).thenReturn(0L);
    when(contractRepository.findActiveContractWithBedAndRoomByTenantId(tenantId))
        .thenReturn(Optional.of(activeContract));
    when(contractRenewalRepository.findByContractIdOrderBySequenceNoDesc(activeContract.getId()))
        .thenReturn(List.of());
    when(bedRepository.countByRoomIdAndStatus(room.getId(), BedStatus.OCCUPIED)).thenReturn(1L);
    when(contractRepository.findActiveRoommateContracts(room.getId(), tenantId))
        .thenReturn(List.of());

    TenantRoomCardResponse card = expiredService.getRoomCard(tenantUserId);

    assertThat(card.hasActiveResidency()).isTrue();
    assertThat(card.currentRoom().remainingDays()).isZero();
  }

  @Test
  @DisplayName(
      "Debt summary computes exact DEBT, overdue DEBT, PENDING_CONFIRMATION (never counted in overdue), and nearestDueDate")
  void getRoomCard_mixedInvoices_computesExactDebtSummaryAndZeroFallback() {
    Invoice overdueDebt =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202610-1")
            .status(InvoiceStatus.DEBT)
            .dueOn(LocalDate.of(2026, 10, 5))
            .amount(new BigDecimal("1500000"))
            .build();
    Invoice dueTodayDebt =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202611-1")
            .status(InvoiceStatus.DEBT)
            .dueOn(FIXED_TODAY) // due today -> DEBT, NOT overdue
            .amount(new BigDecimal("1600000"))
            .build();
    Invoice futureDebt =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202612-1")
            .status(InvoiceStatus.DEBT)
            .dueOn(LocalDate.of(2026, 12, 5))
            .amount(new BigDecimal("1700000"))
            .build();
    Invoice pastDuePendingConfirmation =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202609-1")
            .status(InvoiceStatus.PENDING_CONFIRMATION)
            .dueOn(LocalDate.of(2026, 9, 5))
            .amount(new BigDecimal("1400000"))
            .build();
    Invoice paidInvoice =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202608-1")
            .status(InvoiceStatus.PAID)
            .dueOn(LocalDate.of(2026, 8, 5))
            .amount(new BigDecimal("1300000"))
            .build();

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId))
        .thenReturn(
            List.of(
                futureDebt, dueTodayDebt, overdueDebt, pastDuePendingConfirmation, paidInvoice));
    when(notificationRepository.countByTenantIdAndReadAtIsNull(tenantId)).thenReturn(1L);
    when(contractRepository.findActiveContractWithBedAndRoomByTenantId(tenantId))
        .thenReturn(Optional.of(activeContract));
    when(contractRenewalRepository.findByContractIdOrderBySequenceNoDesc(activeContract.getId()))
        .thenReturn(List.of());
    when(bedRepository.countByRoomIdAndStatus(room.getId(), BedStatus.OCCUPIED)).thenReturn(1L);
    when(contractRepository.findActiveRoommateContracts(room.getId(), tenantId))
        .thenReturn(List.of());

    TenantDebtSummaryResponse summary = service.getRoomCard(tenantUserId).debtSummary();

    assertThat(summary.debtInvoiceCount()).isEqualTo(3L);
    assertThat(summary.debtAmount()).isEqualByComparingTo(new BigDecimal("4800000"));
    assertThat(summary.overdueInvoiceCount()).isEqualTo(1L);
    assertThat(summary.overdueAmount()).isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(summary.pendingConfirmationCount()).isEqualTo(1L);
    assertThat(summary.pendingConfirmationAmount()).isEqualByComparingTo(new BigDecimal("1400000"));
    assertThat(summary.nearestDueDate()).isEqualTo(LocalDate.of(2026, 10, 5));

    // When only PAID invoices exist, all amounts default to BigDecimal.ZERO and nearestDueDate is
    // null
    when(invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId))
        .thenReturn(List.of(paidInvoice));

    TenantDebtSummaryResponse emptySummary = service.getRoomCard(tenantUserId).debtSummary();
    assertThat(emptySummary.debtInvoiceCount()).isZero();
    assertThat(emptySummary.debtAmount()).isEqualTo(BigDecimal.ZERO);
    assertThat(emptySummary.overdueInvoiceCount()).isZero();
    assertThat(emptySummary.overdueAmount()).isEqualTo(BigDecimal.ZERO);
    assertThat(emptySummary.pendingConfirmationCount()).isZero();
    assertThat(emptySummary.pendingConfirmationAmount()).isEqualTo(BigDecimal.ZERO);
    assertThat(emptySummary.nearestDueDate()).isNull();
  }

  @Test
  @DisplayName(
      "CHECKED_OUT tenant hides currentRoom/roommates without querying room/contract repositories, while preserving debtSummary, history access, and unread count")
  void getRoomCard_checkedOutTenant_returnsNullCurrentRoomWithHistoryAndDebtSummary() {
    activeTenant.setResidentStatus(ResidentStatus.CHECKED_OUT);

    Invoice overdueDebt =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202610-1")
            .status(InvoiceStatus.DEBT)
            .dueOn(LocalDate.of(2026, 10, 5))
            .amount(new BigDecimal("1500000"))
            .build();
    Invoice pending =
        Invoice.builder()
            .id(UUID.randomUUID())
            .invoiceCode("INV-202609-1")
            .status(InvoiceStatus.PENDING_CONFIRMATION)
            .dueOn(LocalDate.of(2026, 9, 5))
            .amount(new BigDecimal("1200000"))
            .build();

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId))
        .thenReturn(List.of(overdueDebt, pending));
    when(notificationRepository.countByTenantIdAndReadAtIsNull(tenantId)).thenReturn(2L);

    TenantRoomCardResponse card = service.getRoomCard(tenantUserId);

    assertThat(card.tenantId()).isEqualTo(tenantId);
    assertThat(card.residentStatus()).isEqualTo(ResidentStatus.CHECKED_OUT);
    assertThat(card.hasActiveResidency()).isFalse();
    assertThat(card.currentRoom()).isNull();
    assertThat(card.statusMessage())
        .isEqualTo(
            "Không có hợp đồng cư trú hiện hành. Bạn vẫn có thể tra cứu hợp đồng cũ, hóa đơn và thông báo cá nhân.");
    assertThat(card.hasHistoryAccess()).isTrue();
    assertThat(card.unreadNotificationCount()).isEqualTo(2L);
    assertThat(card.debtSummary().debtInvoiceCount()).isEqualTo(1L);
    assertThat(card.debtSummary().debtAmount()).isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(card.debtSummary().overdueInvoiceCount()).isEqualTo(1L);
    assertThat(card.debtSummary().overdueAmount()).isEqualByComparingTo(new BigDecimal("1500000"));
    assertThat(card.debtSummary().pendingConfirmationCount()).isEqualTo(1L);
    assertThat(card.debtSummary().pendingConfirmationAmount())
        .isEqualByComparingTo(new BigDecimal("1200000"));
    assertThat(card.debtSummary().nearestDueDate()).isEqualTo(LocalDate.of(2026, 10, 5));

    verifyNoInteractions(contractRepository, contractRenewalRepository, bedRepository);
  }

  @Test
  @DisplayName(
      "ACTIVE tenant without an ACTIVE contract gracefully falls back to hasActiveResidency=false")
  void getRoomCard_activeTenantWithoutContract_fallsBackToNoActiveResidency() {
    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(activeTenant));
    when(invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId))
        .thenReturn(List.of());
    when(notificationRepository.countByTenantIdAndReadAtIsNull(tenantId)).thenReturn(0L);
    when(contractRepository.findActiveContractWithBedAndRoomByTenantId(tenantId))
        .thenReturn(Optional.empty());

    TenantRoomCardResponse card = service.getRoomCard(tenantUserId);

    assertThat(card.hasActiveResidency()).isFalse();
    assertThat(card.currentRoom()).isNull();
    assertThat(card.statusMessage()).isNotBlank();
    assertThat(card.hasHistoryAccess()).isTrue();
    verifyNoInteractions(contractRenewalRepository, bedRepository);
  }

  @Test
  @DisplayName("Missing tenant user throws 404 TENANT_404")
  void getRoomCard_missingTenant_throwsTenantNotFound() {
    UUID missingUserId = UUID.randomUUID();
    when(tenantRepository.findByUserId(missingUserId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getRoomCard(missingUserId))
        .isInstanceOf(BaseAppException.class)
        .hasFieldOrPropertyWithValue("errorCode", TenantErrorCode.TENANT_NOT_FOUND);

    assertThatThrownBy(() -> service.getRoomCard(null))
        .isInstanceOf(BaseAppException.class)
        .hasFieldOrPropertyWithValue("errorCode", TenantErrorCode.TENANT_NOT_FOUND);
  }
}
