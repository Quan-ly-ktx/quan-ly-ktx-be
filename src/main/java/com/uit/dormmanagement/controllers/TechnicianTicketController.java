package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.request.ticket.CompleteTechnicianTicketRequest;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketImageContent;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.enums.TicketStatus;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(
    name = "Maintenance Tickets (Technician)",
    description = "Maintenance ticket execution endpoints for technicians")
@RestController
@RequestMapping("/api/v1/technician/tickets")
@RequiredArgsConstructor
public class TechnicianTicketController {

  private final TicketService ticketService;
  private final ResponseFactory responseFactory;

  @Operation(summary = "Get assigned maintenance tickets")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @GetMapping
  public ResponseEntity<SingleResponse<PageResponse<TicketSummaryResponse>>> getAssignedTickets(
      @AuthenticationPrincipal UserPrincipal principal,
      @RequestParam(required = false) TicketStatus status,
      Pageable pageable) {
    Page<TicketSummaryResponse> page =
        ticketService.getTechnicianTickets(principal.getId(), status, pageable);
    return responseFactory.successPage(page, "Lấy danh sách công việc được giao thành công");
  }

  @Operation(summary = "Get assigned maintenance ticket detail")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @GetMapping("/{id}")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> getAssignedTicketById(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    TicketDetailResponse response = ticketService.getTechnicianTicketById(principal.getId(), id);
    return responseFactory.success(response, "Lấy chi tiết công việc thành công");
  }

  @Operation(summary = "Start working on an assigned maintenance ticket")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @PatchMapping("/{id}/start")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> startTicket(
      @AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
    TicketDetailResponse response = ticketService.startTechnicianTicket(principal.getId(), id);
    return responseFactory.success(response, "Đã bắt đầu xử lý sự cố");
  }

  @Operation(summary = "Complete an assigned maintenance ticket")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @PatchMapping(value = "/{id}/complete", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<SingleResponse<TicketDetailResponse>> completeTicket(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable UUID id,
      @Valid @RequestBody CompleteTechnicianTicketRequest request) {
    TicketDetailResponse response =
        ticketService.completeTechnicianTicket(principal.getId(), id, request);
    return responseFactory.success(response, "Hoàn thành xử lý sự cố thành công");
  }

  @Operation(summary = "Complete an assigned maintenance ticket with resolution image")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @PatchMapping(value = "/{id}/complete", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<SingleResponse<TicketDetailResponse>> completeTicketWithImage(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable UUID id,
      @RequestPart("data") @Valid CompleteTechnicianTicketRequest request,
      @RequestPart(value = "resolutionImage", required = false) MultipartFile resolutionImage) {
    TicketDetailResponse response =
        ticketService.completeTechnicianTicket(principal.getId(), id, request, resolutionImage);
    return responseFactory.success(response, "Hoàn thành xử lý sự cố thành công");
  }

  @Operation(
      summary = "Upload ticket resolution image",
      description = "Upload or replace private resolution photo for assigned ticket")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @PostMapping(value = "/{id}/resolution-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<SingleResponse<TicketDetailResponse>> uploadResolutionImage(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable UUID id,
      @RequestParam(value = "file", required = false) MultipartFile file) {
    TicketDetailResponse response =
        ticketService.uploadTechnicianResolutionImage(principal.getId(), id, file);
    return responseFactory.success(response, "Tải lên ảnh nghiệm thu sự cố thành công");
  }

  @Operation(
      summary = "Stream assigned ticket report image",
      description = "Stream private incident scene photo for assigned technician")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @RequestMapping(
      value = "/{id}/report-image",
      method = {RequestMethod.GET, RequestMethod.HEAD})
  public ResponseEntity<Resource> getReportImage(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable UUID id,
      HttpMethod httpMethod) {
    TicketImageContent content = ticketService.loadReportImageForTechnician(principal.getId(), id);
    return StreamingResponseUtils.okInline(
        content.resource(),
        content.contentType(),
        content.contentLength(),
        content.downloadFilename(),
        httpMethod);
  }

  @Operation(
      summary = "Stream assigned ticket resolution image",
      description = "Stream private incident resolution photo for assigned technician")
  @PreAuthorize("hasRole('TECHNICIAN')")
  @RequestMapping(
      value = "/{id}/resolution-image",
      method = {RequestMethod.GET, RequestMethod.HEAD})
  public ResponseEntity<Resource> getResolutionImage(
      @AuthenticationPrincipal UserPrincipal principal,
      @PathVariable UUID id,
      HttpMethod httpMethod) {
    TicketImageContent content =
        ticketService.loadResolutionImageForTechnician(principal.getId(), id);
    return StreamingResponseUtils.okInline(
        content.resource(),
        content.contentType(),
        content.contentLength(),
        content.downloadFilename(),
        httpMethod);
  }
}
