package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.request.violation.CreateViolationRequest;
import com.uit.dormmanagement.dtos.request.violation.UpdateViolationRequest;
import com.uit.dormmanagement.dtos.response.violation.ViolationDetailResponse;
import com.uit.dormmanagement.dtos.response.violation.ViolationSummaryResponse;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ViolationService {

  Page<ViolationSummaryResponse> getViolations(
      Pageable pageable,
      UUID tenantId,
      ViolationType violationType,
      ViolationLevel level,
      LocalDate fromDate,
      LocalDate toDate,
      String search);

  ViolationDetailResponse getViolationById(UUID violationId);

  Page<ViolationDetailResponse> getTenantViolations(UUID userId, Pageable pageable);

  ViolationDetailResponse getTenantViolationById(UUID userId, UUID violationId);

  ViolationDetailResponse createViolation(CreateViolationRequest request);

  ViolationDetailResponse updateViolation(UUID violationId, UpdateViolationRequest request);

  void deleteViolation(UUID violationId);
}
