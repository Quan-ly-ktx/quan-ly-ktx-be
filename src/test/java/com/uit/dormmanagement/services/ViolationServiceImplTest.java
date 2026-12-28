package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.uit.dormmanagement.dtos.request.violation.CreateViolationRequest;
import com.uit.dormmanagement.dtos.request.violation.UpdateViolationRequest;
import com.uit.dormmanagement.dtos.response.violation.ViolationDetailResponse;
import com.uit.dormmanagement.dtos.response.violation.ViolationSummaryResponse;
import com.uit.dormmanagement.entities.StaffProfile;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.entities.Violation;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.ViolationErrorCode;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.ViolationRepository;
import com.uit.dormmanagement.services.impl.ViolationServiceImpl;
import java.math.BigDecimal;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class ViolationServiceImplTest {

  @Mock private ViolationRepository violationRepository;
  @Mock private TenantRepository tenantRepository;
  @Mock private StaffProfileRepository staffProfileRepository;
  @Mock private ViolationCodeGenerator violationCodeGenerator;
  @Mock private NotificationService notificationService;

  private ViolationServiceImpl service;

  private UUID tenantId;
  private UUID staffId;
  private UUID violationId;
  private Tenant tenant;
  private StaffProfile managerStaff;

  @BeforeEach
  void setUp() {
    service =
        new ViolationServiceImpl(
            violationRepository,
            tenantRepository,
            staffProfileRepository,
            violationCodeGenerator,
            notificationService);

    tenantId = UUID.randomUUID();
    staffId = UUID.randomUUID();
    violationId = UUID.randomUUID();

    tenant =
        Tenant.builder()
            .id(tenantId)
            .tenantCode("KT001")
            .fullName("Le Thi B")
            .gender(GenderPolicy.FEMALE)
            .idCardNumber("079204009999")
            .phone("0902345678")
            .permanentAddress("TP.HCM")
            .residentStatus(ResidentStatus.ACTIVE)
            .build();

    User managerUser =
        User.builder()
            .id(UUID.randomUUID())
            .email("manager@uit.edu.vn")
            .role(UserRole.MANAGER)
            .status(UserStatus.ACTIVE)
            .build();

    managerStaff =
        StaffProfile.builder()
            .id(staffId)
            .user(managerUser)
            .fullName("Nguyen Quan Ly")
            .phone("0909111222")
            .build();
  }

  private Violation sampleViolation() {
    return Violation.builder()
        .id(violationId)
        .violationCode("VP-261220-0001")
        .tenant(tenant)
        .issuedByStaff(managerStaff)
        .occurredOn(LocalDate.of(2026, 12, 20))
        .violationType(ViolationType.NOISE)
        .level(ViolationLevel.WARNING)
        .fineAmount(BigDecimal.ZERO)
        .note("Gây ồn sau 23h")
        .createdAt(Instant.parse("2026-12-20T16:30:00Z"))
        .build();
  }

  @Test
  @DisplayName("getViolations: trims search query, passes null for blank search, and maps summary")
  void getViolations_trimsSearchAndMapsSummary() {
    Pageable pageable = PageRequest.of(0, 10);
    LocalDate from = LocalDate.of(2026, 12, 1);
    LocalDate to = LocalDate.of(2026, 12, 31);
    Violation violation = sampleViolation();

    when(violationRepository.findViolationsWithFilters(
            tenantId, ViolationType.NOISE, ViolationLevel.WARNING, from, to, "KT001", pageable))
        .thenReturn(new PageImpl<>(List.of(violation), pageable, 1));

    Page<ViolationSummaryResponse> page =
        service.getViolations(
            pageable, tenantId, ViolationType.NOISE, ViolationLevel.WARNING, from, to, "  KT001 ");

    assertThat(page.getContent()).hasSize(1);
    ViolationSummaryResponse item = page.getContent().getFirst();
    assertThat(item.getId()).isEqualTo(violationId);
    assertThat(item.getViolationCode()).isEqualTo("VP-261220-0001");
    assertThat(item.getTenantName()).isEqualTo("Le Thi B");
    assertThat(item.getTenantCode()).isEqualTo("KT001");
    assertThat(item.getTenantPhone()).isEqualTo("0902345678");
    assertThat(item.getIssuedByStaffName()).isEqualTo("Nguyen Quan Ly");
    assertThat(item.getViolationType()).isEqualTo(ViolationType.NOISE);
    assertThat(item.getLevel()).isEqualTo(ViolationLevel.WARNING);

    when(violationRepository.findViolationsWithFilters(
            null, null, null, null, null, null, pageable))
        .thenReturn(Page.empty(pageable));
    assertThat(service.getViolations(pageable, null, null, null, null, null, "   ").getContent())
        .isEmpty();
    verify(violationRepository)
        .findViolationsWithFilters(null, null, null, null, null, null, pageable);
  }

  @Test
  @DisplayName("getViolationById: maps full detail response and throws VIOLATION_NOT_FOUND")
  void getViolationById_returnsDetailAndThrowsWhenMissing() {
    Violation violation = sampleViolation();
    when(violationRepository.findById(violationId)).thenReturn(Optional.of(violation));

    ViolationDetailResponse detail = service.getViolationById(violationId);

    assertThat(detail.getId()).isEqualTo(violationId);
    assertThat(detail.getTenantId()).isEqualTo(tenantId);
    assertThat(detail.getTenantIdCard()).isEqualTo("079204009999");
    assertThat(detail.getIssuedByStaffId()).isEqualTo(staffId);
    assertThat(detail.getIssuedByStaffPhone()).isEqualTo("0909111222");
    assertThat(detail.getNote()).isEqualTo("Gây ồn sau 23h");

    UUID missingId = UUID.randomUUID();
    when(violationRepository.findById(missingId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getViolationById(missingId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.VIOLATION_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "createViolation: defaults null fineAmount to ZERO, formats notification without fine text, and retries duplicate codes")
  void createViolation_defaultsFineAmountAndRetriesDuplicateCode() {
    CreateViolationRequest request =
        CreateViolationRequest.builder()
            .tenantId(tenantId)
            .issuedByStaffId(staffId)
            .occurredOn(LocalDate.of(2026, 12, 25))
            .violationType(ViolationType.LATE_RETURN)
            .level(ViolationLevel.REMINDER)
            .fineAmount(null)
            .note("Về sau 23h30")
            .build();

    when(violationCodeGenerator.generate()).thenReturn("VP-261225-0001", "VP-261225-0002");
    when(violationRepository.existsByViolationCode("VP-261225-0001")).thenReturn(true);
    when(violationRepository.existsByViolationCode("VP-261225-0002")).thenReturn(false);
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
    when(staffProfileRepository.findById(staffId)).thenReturn(Optional.of(managerStaff));
    when(violationRepository.save(any(Violation.class)))
        .thenAnswer(
            inv -> {
              Violation saved = inv.getArgument(0);
              saved.setId(violationId);
              return saved;
            });

    ViolationDetailResponse response = service.createViolation(request);

    assertThat(response.getViolationCode()).isEqualTo("VP-261225-0002");
    assertThat(response.getFineAmount()).isEqualByComparingTo(BigDecimal.ZERO);

    ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
    verify(notificationService)
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.VIOLATION_CREATED),
            eq("Biên bản vi phạm mới"),
            bodyCaptor.capture(),
            eq("VIOLATION_CREATED_" + violationId));
    assertThat(bodyCaptor.getValue())
        .contains("VP-261225-0002")
        .contains("Về muộn")
        .contains("Nhắc nhở")
        .doesNotContain(", phạt ");
  }

  @Test
  @DisplayName("createViolation: includes fine amount in notification body when fineAmount > 0")
  void createViolation_withPositiveFineIncludesFineInNotification() {
    CreateViolationRequest request =
        CreateViolationRequest.builder()
            .tenantId(tenantId)
            .issuedByStaffId(staffId)
            .occurredOn(LocalDate.of(2026, 12, 26))
            .violationType(ViolationType.SMOKING_FIRE)
            .level(ViolationLevel.FINE)
            .fineAmount(new BigDecimal("200000"))
            .note("Hút thuốc trong phòng")
            .build();

    when(violationCodeGenerator.generate()).thenReturn("VP-261226-0001");
    when(violationRepository.existsByViolationCode("VP-261226-0001")).thenReturn(false);
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
    when(staffProfileRepository.findById(staffId)).thenReturn(Optional.of(managerStaff));
    when(violationRepository.save(any(Violation.class)))
        .thenAnswer(
            inv -> {
              Violation saved = inv.getArgument(0);
              saved.setId(violationId);
              return saved;
            });

    ViolationDetailResponse response = service.createViolation(request);

    assertThat(response.getFineAmount()).isEqualByComparingTo("200000");
    ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
    verify(notificationService)
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.VIOLATION_CREATED),
            eq("Biên bản vi phạm mới"),
            bodyCaptor.capture(),
            eq("VIOLATION_CREATED_" + violationId));
    assertThat(bodyCaptor.getValue()).contains(", phạt 200000 VNĐ");
  }

  @Test
  @DisplayName(
      "createViolation: validates tenant, active staff, and code retry limit (>10 collisions)")
  void createViolation_validatesReferencesAndRetryExhaustion() {
    CreateViolationRequest request =
        CreateViolationRequest.builder()
            .tenantId(tenantId)
            .issuedByStaffId(staffId)
            .occurredOn(LocalDate.of(2026, 12, 26))
            .violationType(ViolationType.HYGIENE)
            .level(ViolationLevel.REMINDER)
            .build();

    // 1. Exhausted code retries
    when(violationCodeGenerator.generate()).thenReturn("VP-DUP");
    when(violationRepository.existsByViolationCode("VP-DUP")).thenReturn(true);
    assertThatThrownBy(() -> service.createViolation(request))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("10 attempts");

    // 2. Tenant not found
    when(violationCodeGenerator.generate()).thenReturn("VP-261226-0002");
    when(violationRepository.existsByViolationCode("VP-261226-0002")).thenReturn(false);
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createViolation(request))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.TENANT_NOT_FOUND);

    // 3. Staff not found
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
    when(staffProfileRepository.findById(staffId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createViolation(request))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.STAFF_NOT_FOUND);

    // 4. Staff locked
    StaffProfile lockedStaff =
        StaffProfile.builder()
            .id(staffId)
            .user(
                User.builder()
                    .id(UUID.randomUUID())
                    .role(UserRole.MANAGER)
                    .status(UserStatus.LOCKED)
                    .build())
            .fullName("Locked Manager")
            .build();
    when(staffProfileRepository.findById(staffId)).thenReturn(Optional.of(lockedStaff));
    assertThatThrownBy(() -> service.createViolation(request))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.STAFF_NOT_FOUND);

    verify(violationRepository, never()).save(any());
  }

  @Test
  @DisplayName(
      "updateViolation: updates non-null fields, preserves null fields on partial update, and throws when missing")
  void updateViolation_updatesFullAndPartialFields() {
    Violation violation = sampleViolation();
    when(violationRepository.findByIdForUpdate(violationId)).thenReturn(Optional.of(violation));
    when(violationRepository.save(violation)).thenReturn(violation);

    UpdateViolationRequest fullUpdate =
        UpdateViolationRequest.builder()
            .occurredOn(LocalDate.of(2026, 12, 22))
            .violationType(ViolationType.OUTSIDER)
            .level(ViolationLevel.FINE)
            .fineAmount(new BigDecimal("150000"))
            .note("Đưa khách ngoài qua đêm")
            .build();

    ViolationDetailResponse updated = service.updateViolation(violationId, fullUpdate);
    assertThat(updated.getOccurredOn()).isEqualTo(LocalDate.of(2026, 12, 22));
    assertThat(updated.getViolationType()).isEqualTo(ViolationType.OUTSIDER);
    assertThat(updated.getLevel()).isEqualTo(ViolationLevel.FINE);
    assertThat(updated.getFineAmount()).isEqualByComparingTo("150000");
    assertThat(updated.getNote()).isEqualTo("Đưa khách ngoài qua đêm");

    // Partial update with all nulls keeps previous values
    UpdateViolationRequest emptyUpdate = UpdateViolationRequest.builder().build();
    ViolationDetailResponse preserved = service.updateViolation(violationId, emptyUpdate);
    assertThat(preserved.getOccurredOn()).isEqualTo(LocalDate.of(2026, 12, 22));
    assertThat(preserved.getViolationType()).isEqualTo(ViolationType.OUTSIDER);
    assertThat(preserved.getFineAmount()).isEqualByComparingTo("150000");

    // Missing violation
    UUID missingId = UUID.randomUUID();
    when(violationRepository.findByIdForUpdate(missingId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.updateViolation(missingId, fullUpdate))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.VIOLATION_NOT_FOUND);
  }

  @Test
  @DisplayName("deleteViolation: locks and deletes existing violation, throws VIOLATION_NOT_FOUND")
  void deleteViolation_deletesOrThrowsNotFound() {
    Violation violation = sampleViolation();
    when(violationRepository.findByIdForUpdate(violationId)).thenReturn(Optional.of(violation));

    service.deleteViolation(violationId);
    verify(violationRepository).delete(violation);

    UUID missingId = UUID.randomUUID();
    when(violationRepository.findByIdForUpdate(missingId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.deleteViolation(missingId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.VIOLATION_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "getTenantViolations: returns paged violations for authenticated tenant or throws TENANT_NOT_FOUND")
  void getTenantViolations_returnsPagedOrThrowsTenantNotFound() {
    UUID userId = UUID.randomUUID();
    Violation violation = sampleViolation();
    PageRequest pageable = PageRequest.of(0, 10);

    when(tenantRepository.findByUserId(userId)).thenReturn(Optional.of(tenant));
    when(violationRepository.findByTenantIdOrderByOccurredOnDescCreatedAtDesc(tenantId, pageable))
        .thenReturn(new PageImpl<>(List.of(violation), pageable, 1));

    var page = service.getTenantViolations(userId, pageable);
    assertThat(page.getTotalElements()).isEqualTo(1);
    assertThat(page.getContent().get(0).getId()).isEqualTo(violationId);
    assertThat(page.getContent().get(0).getNote()).isEqualTo(violation.getNote());

    UUID unknownUserId = UUID.randomUUID();
    when(tenantRepository.findByUserId(unknownUserId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getTenantViolations(unknownUserId, pageable))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.TENANT_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "getTenantViolationById: returns owned violation detail or throws VIOLATION_NOT_FOUND / TENANT_NOT_FOUND")
  void getTenantViolationById_enforcesOwnership() {
    UUID userId = UUID.randomUUID();
    Violation violation = sampleViolation();

    when(tenantRepository.findByUserId(userId)).thenReturn(Optional.of(tenant));
    when(violationRepository.findByIdAndTenantId(violationId, tenantId))
        .thenReturn(Optional.of(violation));

    ViolationDetailResponse response = service.getTenantViolationById(userId, violationId);
    assertThat(response.getId()).isEqualTo(violationId);
    assertThat(response.getNote()).isEqualTo(violation.getNote());

    UUID otherViolationId = UUID.randomUUID();
    when(violationRepository.findByIdAndTenantId(otherViolationId, tenantId))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getTenantViolationById(userId, otherViolationId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.VIOLATION_NOT_FOUND);

    UUID unknownUserId = UUID.randomUUID();
    when(tenantRepository.findByUserId(unknownUserId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getTenantViolationById(unknownUserId, violationId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(ViolationErrorCode.TENANT_NOT_FOUND);
  }
}
