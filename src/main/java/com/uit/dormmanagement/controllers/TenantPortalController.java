package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantRoomCardResponse;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.TenantPortalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Tenant Portal",
    description = "Tenant electronic room card and residency summary (FR-25)")
@RestController
@RequestMapping("/api/v1/tenant/portal")
@PreAuthorize("hasRole('TENANT')")
@RequiredArgsConstructor
public class TenantPortalController extends AbstractBaseController {

  private final TenantPortalService tenantPortalService;

  @Operation(
      summary = "Get my electronic room card",
      description =
          "Get authenticated tenant's electronic room card, including active room and roommate whitelist or checked-out history access state (FR-25)")
  @GetMapping("/room-card")
  public ResponseEntity<SingleResponse<TenantRoomCardResponse>> getRoomCard(
      @AuthenticationPrincipal UserPrincipal principal) {
    UUID tenantUserId = principal != null ? principal.getId() : null;
    TenantRoomCardResponse response = tenantPortalService.getRoomCard(tenantUserId);
    return responseFactory.success(response, "Lấy thông tin thẻ phòng điện tử thành công");
  }
}
