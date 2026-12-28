package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.dtos.request.violation.CreateViolationRequest;
import com.uit.dormmanagement.dtos.request.violation.UpdateViolationRequest;
import com.uit.dormmanagement.dtos.response.violation.ViolationDetailResponse;
import com.uit.dormmanagement.dtos.response.violation.ViolationSummaryResponse;
import com.uit.dormmanagement.entities.StaffProfile;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.Violation;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.ViolationErrorCode;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.ViolationRepository;
import com.uit.dormmanagement.services.NotificationService;
import com.uit.dormmanagement.services.ViolationCodeGenerator;
import com.uit.dormmanagement.services.ViolationService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ViolationServiceImpl implements ViolationService {

  private final ViolationRepository violationRepository;
  private final TenantRepository tenantRepository;
  private final StaffProfileRepository staffProfileRepository;
  private final ViolationCodeGenerator violationCodeGenerator;
  private final NotificationService notificationService;

  private record LockedViolationAggregate(Violation violation) {}

  private LockedViolationAggregate lockViolation(UUID violationId) {
    Violation violation =
        violationRepository
            .findByIdForUpdate(violationId)
            .orElseThrow(() -> new BaseAppException(ViolationErrorCode.VIOLATION_NOT_FOUND));
    return new LockedViolationAggregate(violation);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<ViolationSummaryResponse> getViolations(
      Pageable pageable,
      UUID tenantId,
      ViolationType violationType,
      ViolationLevel level,
      LocalDate fromDate,
      LocalDate toDate,
      String search) {
    String query = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
    Page<Violation> page =
        violationRepository.findViolationsWithFilters(
            tenantId, violationType, level, fromDate, toDate, query, pageable);
    return page.map(this::toSummaryResponse);
  }

  @Override
  @Transactional(readOnly = true)
  public ViolationDetailResponse getViolationById(UUID violationId) {
    Violation violation =
        violationRepository
            .findById(violationId)
            .orElseThrow(() -> new BaseAppException(ViolationErrorCode.VIOLATION_NOT_FOUND));
    return toDetailResponse(violation);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<ViolationDetailResponse> getTenantViolations(UUID userId, Pageable pageable) {
    Tenant tenant =
        tenantRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(ViolationErrorCode.TENANT_NOT_FOUND));
    Page<Violation> page =
        violationRepository.findByTenantIdOrderByOccurredOnDescCreatedAtDesc(
            tenant.getId(), pageable);
    return page.map(this::toDetailResponse);
  }

  @Override
  @Transactional(readOnly = true)
  public ViolationDetailResponse getTenantViolationById(UUID userId, UUID violationId) {
    Tenant tenant =
        tenantRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(ViolationErrorCode.TENANT_NOT_FOUND));
    Violation violation =
        violationRepository
            .findByIdAndTenantId(violationId, tenant.getId())
            .orElseThrow(() -> new BaseAppException(ViolationErrorCode.VIOLATION_NOT_FOUND));
    return toDetailResponse(violation);
  }

  @Override
  @Transactional
  public ViolationDetailResponse createViolation(CreateViolationRequest request) {
    String violationCode = generateUniqueViolationCode();

    Tenant tenant =
        tenantRepository
            .findById(request.getTenantId())
            .orElseThrow(() -> new BaseAppException(ViolationErrorCode.TENANT_NOT_FOUND));

    StaffProfile issuedByStaff =
        staffProfileRepository
            .findById(request.getIssuedByStaffId())
            .orElseThrow(() -> new BaseAppException(ViolationErrorCode.STAFF_NOT_FOUND));
    if (issuedByStaff.getUser().getStatus() != UserStatus.ACTIVE) {
      throw new BaseAppException(ViolationErrorCode.STAFF_NOT_FOUND);
    }

    Violation violation =
        Violation.builder()
            .violationCode(violationCode)
            .tenant(tenant)
            .issuedByStaff(issuedByStaff)
            .occurredOn(request.getOccurredOn())
            .violationType(request.getViolationType())
            .level(request.getLevel())
            .fineAmount(request.getFineAmount() != null ? request.getFineAmount() : BigDecimal.ZERO)
            .note(request.getNote())
            .build();

    Violation savedViolation = violationRepository.save(violation);

    // Create notification for tenant
    notificationService.createNotification(
        tenant.getId(),
        NotificationEventType.VIOLATION_CREATED,
        "Biên bản vi phạm mới",
        "Bạn có biên bản vi phạm "
            + violationCode
            + " ("
            + request.getViolationType().getDisplayName()
            + ") "
            + "với mức độ "
            + request.getLevel().getDisplayName()
            + (request.getFineAmount() != null
                    && request.getFineAmount().compareTo(BigDecimal.ZERO) > 0
                ? ", phạt " + request.getFineAmount() + " VNĐ"
                : ""),
        "VIOLATION_CREATED_" + savedViolation.getId());

    log.info("Created violation {} for tenant {}", violationCode, tenant.getFullName());
    return toDetailResponse(savedViolation);
  }

  @Override
  @Transactional
  public ViolationDetailResponse updateViolation(UUID violationId, UpdateViolationRequest request) {
    LockedViolationAggregate aggregate = lockViolation(violationId);
    Violation violation = aggregate.violation();

    if (request.getOccurredOn() != null) {
      violation.setOccurredOn(request.getOccurredOn());
    }
    if (request.getViolationType() != null) {
      violation.setViolationType(request.getViolationType());
    }
    if (request.getLevel() != null) {
      violation.setLevel(request.getLevel());
    }
    if (request.getFineAmount() != null) {
      violation.setFineAmount(request.getFineAmount());
    }
    if (request.getNote() != null) {
      violation.setNote(request.getNote());
    }

    Violation savedViolation = violationRepository.save(violation);
    return toDetailResponse(savedViolation);
  }

  @Override
  @Transactional
  public void deleteViolation(UUID violationId) {
    LockedViolationAggregate aggregate = lockViolation(violationId);
    Violation violation = aggregate.violation();

    violationRepository.delete(violation);
    log.info("Deleted violation {}", violation.getViolationCode());
  }

  private String generateUniqueViolationCode() {
    String code;
    int attempts = 0;
    do {
      code = violationCodeGenerator.generate();
      attempts++;
      if (attempts > 10) {
        throw new IllegalStateException(
            "Unable to generate unique violation code after 10 attempts");
      }
    } while (violationRepository.existsByViolationCode(code));
    return code;
  }

  private ViolationSummaryResponse toSummaryResponse(Violation violation) {
    return ViolationSummaryResponse.builder()
        .id(violation.getId())
        .violationCode(violation.getViolationCode())
        .tenantName(violation.getTenant().getFullName())
        .tenantCode(violation.getTenant().getTenantCode())
        .tenantPhone(violation.getTenant().getPhone())
        .issuedByStaffName(violation.getIssuedByStaff().getFullName())
        .occurredOn(violation.getOccurredOn())
        .violationType(violation.getViolationType())
        .level(violation.getLevel())
        .fineAmount(violation.getFineAmount())
        .createdAt(violation.getCreatedAt())
        .build();
  }

  private ViolationDetailResponse toDetailResponse(Violation violation) {
    return ViolationDetailResponse.builder()
        .id(violation.getId())
        .violationCode(violation.getViolationCode())
        .tenantId(violation.getTenant().getId())
        .tenantName(violation.getTenant().getFullName())
        .tenantCode(violation.getTenant().getTenantCode())
        .tenantPhone(violation.getTenant().getPhone())
        .tenantIdCard(violation.getTenant().getIdCardNumber())
        .issuedByStaffId(violation.getIssuedByStaff().getId())
        .issuedByStaffName(violation.getIssuedByStaff().getFullName())
        .issuedByStaffPhone(violation.getIssuedByStaff().getPhone())
        .occurredOn(violation.getOccurredOn())
        .violationType(violation.getViolationType())
        .level(violation.getLevel())
        .fineAmount(violation.getFineAmount())
        .note(violation.getNote())
        .createdAt(violation.getCreatedAt())
        .build();
  }
}
