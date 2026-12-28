package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.violation.ViolationDetailResponse;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.ViolationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Violations (Tenant)",
    description = "Personal discipline and violation history endpoints for tenants")
@RestController
@RequestMapping("/api/v1/tenant/violations")
@PreAuthorize("hasRole('TENANT')")
@RequiredArgsConstructor
public class TenantViolationController {

  private final ViolationService violationService;
  private final ResponseFactory responseFactory;

  @Operation(
      summary = "Get my violations",
      description = "Retrieve paginated personal violation history for the authenticated tenant")
  @GetMapping
  public ResponseEntity<SingleResponse<PageResponse<ViolationDetailResponse>>> getMyViolations(
      @AuthenticationPrincipal UserPrincipal principal, Pageable pageable) {
    Page<ViolationDetailResponse> page =
        violationService.getTenantViolations(principal.getId(), pageable);
    return responseFactory.successPage(page, "Lấy lịch sử vi phạm thành công");
  }

  @Operation(
      summary = "Get my violation detail",
      description = "Retrieve a single violation record owned by the authenticated tenant")
  @GetMapping("/{id}")
  public ResponseEntity<SingleResponse<ViolationDetailResponse>> getMyViolationById(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    ViolationDetailResponse response =
        violationService.getTenantViolationById(principal.getId(), id);
    return responseFactory.success(response, "Lấy chi tiết vi phạm thành công");
  }
}
