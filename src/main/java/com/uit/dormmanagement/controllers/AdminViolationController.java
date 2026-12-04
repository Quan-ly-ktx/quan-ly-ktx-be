package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.request.violation.CreateViolationRequest;
import com.uit.dormmanagement.dtos.request.violation.UpdateViolationRequest;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.base.SuccessResponse;
import com.uit.dormmanagement.dtos.response.violation.ViolationDetailResponse;
import com.uit.dormmanagement.dtos.response.violation.ViolationSummaryResponse;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.services.ViolationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Violations (Admin)",
    description = "Discipline and violation management endpoints for managers")
@RestController
@RequestMapping("/api/v1/admin/violations")
@RequiredArgsConstructor
public class AdminViolationController {

  private final ViolationService violationService;
  private final ResponseFactory responseFactory;

  @Operation(
      summary = "Get violations list",
      description = "Retrieve paginated list of violations with filters")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping
  public ResponseEntity<SingleResponse<PageResponse<ViolationSummaryResponse>>> getViolations(
      Pageable pageable,
      @RequestParam(required = false) UUID tenantId,
      @RequestParam(required = false) ViolationType violationType,
      @RequestParam(required = false) ViolationLevel level,
      @RequestParam(required = false) LocalDate fromDate,
      @RequestParam(required = false) LocalDate toDate,
      @RequestParam(required = false) String search) {
    Page<ViolationSummaryResponse> page =
        violationService.getViolations(
            pageable, tenantId, violationType, level, fromDate, toDate, search);
    return responseFactory.successPage(page, "Lấy danh sách vi phạm thành công");
  }

  @Operation(summary = "Get violation detail", description = "Retrieve violation details by ID")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/{id}")
  public ResponseEntity<SingleResponse<ViolationDetailResponse>> getViolationById(
      @PathVariable UUID id) {
    ViolationDetailResponse response = violationService.getViolationById(id);
    return responseFactory.success(response, "Lấy chi tiết vi phạm thành công");
  }

  @Operation(
      summary = "Create violation",
      description = "Create a new violation record for a tenant")
  @PreAuthorize("hasRole('MANAGER')")
  @PostMapping
  public ResponseEntity<SingleResponse<ViolationDetailResponse>> createViolation(
      @Valid @RequestBody CreateViolationRequest request) {
    ViolationDetailResponse response = violationService.createViolation(request);
    return responseFactory.success(HttpStatus.CREATED, response, "Tạo biên bản vi phạm thành công");
  }

  @Operation(summary = "Update violation", description = "Update violation details")
  @PreAuthorize("hasRole('MANAGER')")
  @PutMapping("/{id}")
  public ResponseEntity<SingleResponse<ViolationDetailResponse>> updateViolation(
      @PathVariable UUID id, @Valid @RequestBody UpdateViolationRequest request) {
    ViolationDetailResponse response = violationService.updateViolation(id, request);
    return responseFactory.success(response, "Cập nhật vi phạm thành công");
  }

  @Operation(summary = "Delete violation", description = "Delete a violation record")
  @PreAuthorize("hasRole('MANAGER')")
  @DeleteMapping("/{id}")
  public ResponseEntity<SuccessResponse> deleteViolation(@PathVariable UUID id) {
    violationService.deleteViolation(id);
    return responseFactory.success("Xóa vi phạm thành công");
  }
}
