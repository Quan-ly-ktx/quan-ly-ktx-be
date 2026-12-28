package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.request.ticket.CreateTenantTicketRequest;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketImageContent;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.TicketService;
import com.uit.dormmanagement.utils.StreamingResponseUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(
    name = "Maintenance Tickets (Tenant)",
    description = "Tenant maintenance issue reporting endpoints")
@RestController
@RequestMapping("/api/v1/tenant/tickets")
@RequiredArgsConstructor
public class TenantTicketController {

  private final TicketService ticketService;
  private final ResponseFactory responseFactory;

  @Operation(summary = "Report a maintenance issue")
  @PreAuthorize("hasRole('TENANT')")
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<SingleResponse<TicketDetailResponse>> createTicket(
      @AuthenticationPrincipal UserPrincipal principal,
      @ModelAttribute @Valid CreateTenantTicketRequest request,
      @org.springframework.web.bind.annotation.RequestParam(value = "reportImage", required = false)
          MultipartFile reportImage) {
    TicketDetailResponse response =
        ticketService.createTenantTicket(principal.getId(), request, reportImage);
    return responseFactory.success(HttpStatus.CREATED, response, "Báo hỏng vật tư thành công");
  }

  @Operation(summary = "Get my maintenance tickets")
  @PreAuthorize("hasRole('TENANT')")
  @GetMapping
  public ResponseEntity<SingleResponse<PageResponse<TicketSummaryResponse>>> getMyTickets(
      @AuthenticationPrincipal UserPrincipal principal, Pageable pageable) {
    Page<TicketSummaryResponse> page = ticketService.getTenantTickets(principal.getId(), pageable);
    return responseFactory.successPage(page, "Lấy lịch sử báo cáo sự cố thành công");
  }

  @Operation(summary = "Get my maintenance ticket detail")
  @PreAuthorize("hasRole('TENANT')")
  @GetMapping("/{id}")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> getMyTicketById(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    TicketDetailResponse response = ticketService.getTenantTicketById(principal.getId(), id);
    return responseFactory.success(response, "Lấy chi tiết báo cáo sự cố thành công");
  }

  @Operation(
      summary = "Stream my ticket report image",
      description = "Stream private incident scene photo for reporting tenant")
  @PreAuthorize("hasRole('TENANT')")
  @RequestMapping(
      value = "/{id}/report-image",
      method = {RequestMethod.GET, RequestMethod.HEAD})
  public ResponseEntity<Resource> getMyReportImage(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable UUID id,
      HttpMethod httpMethod) {
    TicketImageContent content = ticketService.loadReportImageForTenant(principal.getId(), id);
    return StreamingResponseUtils.okInline(
        content.resource(),
        content.contentType(),
        content.contentLength(),
        content.downloadFilename(),
        httpMethod);
  }

  @Operation(
      summary = "Stream my ticket resolution image",
      description = "Stream private incident resolution photo for reporting tenant")
  @PreAuthorize("hasRole('TENANT')")
  @RequestMapping(
      value = "/{id}/resolution-image",
      method = {RequestMethod.GET, RequestMethod.HEAD})
  public ResponseEntity<Resource> getMyResolutionImage(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable UUID id,
      HttpMethod httpMethod) {
    TicketImageContent content = ticketService.loadResolutionImageForTenant(principal.getId(), id);
    return StreamingResponseUtils.okInline(
        content.resource(),
        content.contentType(),
        content.contentLength(),
        content.downloadFilename(),
        httpMethod);
  }
}
