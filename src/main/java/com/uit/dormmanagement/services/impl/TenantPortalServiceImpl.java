package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.configs.TimeConfig;
import com.uit.dormmanagement.dtos.response.portal.RoommateSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantActiveRoomResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantDebtSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantRoomCardResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.ContractRenewal;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.Room;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.enums.BedStatus;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.TenantErrorCode;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRenewalRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.InvoiceRepository;
import com.uit.dormmanagement.repositories.NotificationRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.services.TenantPortalService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TenantPortalServiceImpl implements TenantPortalService {

  private static final String CHECKED_OUT_STATUS_MESSAGE =
      "Không có hợp đồng cư trú hiện hành. Bạn vẫn có thể tra cứu hợp đồng cũ, hóa đơn và thông báo cá nhân.";

  private final Clock clock;
  private final TenantRepository tenantRepository;
  private final ContractRepository contractRepository;
  private final ContractRenewalRepository contractRenewalRepository;
  private final BedRepository bedRepository;
  private final InvoiceRepository invoiceRepository;
  private final NotificationRepository notificationRepository;

  @Override
  @Transactional(readOnly = true)
  public TenantRoomCardResponse getRoomCard(UUID tenantUserId) {
    if (tenantUserId == null) {
      throw new BaseAppException(TenantErrorCode.TENANT_NOT_FOUND);
    }

    Tenant tenant =
        tenantRepository
            .findByUserId(tenantUserId)
            .orElseThrow(() -> new BaseAppException(TenantErrorCode.TENANT_NOT_FOUND));

    LocalDate today = LocalDate.now(clock.withZone(TimeConfig.DORM_ZONE));
    TenantDebtSummaryResponse debtSummary = computeDebtSummary(tenant.getId(), today);
    long unreadNotificationCount =
        notificationRepository.countByTenantIdAndReadAtIsNull(tenant.getId());

    if (tenant.getResidentStatus() == ResidentStatus.ACTIVE) {
      Optional<Contract> activeContractOpt =
          contractRepository.findActiveContractWithBedAndRoomByTenantId(tenant.getId());
      if (activeContractOpt.isPresent()) {
        TenantActiveRoomResponse currentRoom =
            buildCurrentRoom(tenant, activeContractOpt.get(), today);
        return TenantRoomCardResponse.builder()
            .tenantId(tenant.getId())
            .tenantCode(tenant.getTenantCode())
            .fullName(tenant.getFullName())
            .residentStatus(tenant.getResidentStatus())
            .hasActiveResidency(true)
            .statusMessage(null)
            .hasHistoryAccess(true)
            .currentRoom(currentRoom)
            .debtSummary(debtSummary)
            .unreadNotificationCount(unreadNotificationCount)
            .build();
      }
    }

    return TenantRoomCardResponse.builder()
        .tenantId(tenant.getId())
        .tenantCode(tenant.getTenantCode())
        .fullName(tenant.getFullName())
        .residentStatus(tenant.getResidentStatus())
        .hasActiveResidency(false)
        .statusMessage(CHECKED_OUT_STATUS_MESSAGE)
        .hasHistoryAccess(true)
        .currentRoom(null)
        .debtSummary(debtSummary)
        .unreadNotificationCount(unreadNotificationCount)
        .build();
  }

  private TenantDebtSummaryResponse computeDebtSummary(UUID tenantId, LocalDate today) {
    List<Invoice> invoices =
        invoiceRepository.findByContractTenantIdOrderByBillingPeriodDescIssuedAtDesc(tenantId);

    long debtCount = 0;
    BigDecimal debtAmount = BigDecimal.ZERO;
    long overdueCount = 0;
    BigDecimal overdueAmount = BigDecimal.ZERO;
    long pendingCount = 0;
    BigDecimal pendingAmount = BigDecimal.ZERO;
    LocalDate nearestDueDate = null;

    for (Invoice invoice : invoices) {
      BigDecimal amount = invoice.getAmount() != null ? invoice.getAmount() : BigDecimal.ZERO;
      if (invoice.getStatus() == InvoiceStatus.DEBT) {
        debtCount++;
        debtAmount = debtAmount.add(amount);
        LocalDate dueOn = invoice.getDueOn();
        if (dueOn != null) {
          if (nearestDueDate == null || dueOn.isBefore(nearestDueDate)) {
            nearestDueDate = dueOn;
          }
          if (dueOn.isBefore(today)) {
            overdueCount++;
            overdueAmount = overdueAmount.add(amount);
          }
        }
      } else if (invoice.getStatus() == InvoiceStatus.PENDING_CONFIRMATION) {
        pendingCount++;
        pendingAmount = pendingAmount.add(amount);
      }
    }

    return TenantDebtSummaryResponse.builder()
        .debtInvoiceCount(debtCount)
        .debtAmount(debtAmount)
        .overdueInvoiceCount(overdueCount)
        .overdueAmount(overdueAmount)
        .pendingConfirmationCount(pendingCount)
        .pendingConfirmationAmount(pendingAmount)
        .nearestDueDate(nearestDueDate)
        .build();
  }

  private TenantActiveRoomResponse buildCurrentRoom(
      Tenant tenant, Contract contract, LocalDate today) {
    Bed bed = contract.getBed();
    Room room = bed.getRoom();

    List<ContractRenewal> renewals =
        contractRenewalRepository.findByContractIdOrderBySequenceNoDesc(contract.getId());
    LocalDate effectiveEndDate = contract.getOriginalEndOn();
    BigDecimal effectiveMonthlyRent = contract.getOriginalMonthlyRent();
    if (renewals != null && !renewals.isEmpty()) {
      ContractRenewal latest = renewals.getFirst();
      effectiveEndDate = latest.getNewEndOn();
      effectiveMonthlyRent = latest.getMonthlyRent();
    }

    long remainingDays = Math.max(0L, ChronoUnit.DAYS.between(today, effectiveEndDate));
    int occupiedBeds = (int) bedRepository.countByRoomIdAndStatus(room.getId(), BedStatus.OCCUPIED);

    List<Contract> roommateContracts =
        contractRepository.findActiveRoommateContracts(room.getId(), tenant.getId());
    List<RoommateSummaryResponse> roommates =
        roommateContracts.stream()
            .map(
                c ->
                    new RoommateSummaryResponse(
                        c.getTenant().getFullName(), c.getBed().getBedCode()))
            .toList();

    return TenantActiveRoomResponse.builder()
        .roomId(room.getId())
        .roomNumber(room.getRoomNumber())
        .floor(room.getFloor())
        .genderPolicy(room.getGenderPolicy())
        .totalBeds(room.getTotalBeds())
        .occupiedBeds(occupiedBeds)
        .bedId(bed.getId())
        .bedCode(bed.getBedCode())
        .contractId(contract.getId())
        .contractCode(contract.getContractCode())
        .startDate(contract.getStartDate())
        .effectiveEndDate(effectiveEndDate)
        .remainingDays(remainingDays)
        .effectiveMonthlyRent(effectiveMonthlyRent)
        .roommates(roommates)
        .build();
  }
}
