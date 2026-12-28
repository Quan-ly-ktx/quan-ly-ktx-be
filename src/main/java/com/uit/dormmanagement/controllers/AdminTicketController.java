package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.request.ticket.AssignTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.UpdateTicketRequest;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.PageResponse;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketImageContent;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import com.uit.dormmanagement.services.TicketService;
import com.uit.dormmanagement.utils.StreamingResponseUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(
    name = "Maintenance Tickets (Admin)",
    description = "Incident ticket management endpoints for managers")
@RestController
@RequestMapping("/api/v1/admin/tickets")
@RequiredArgsConstructor
public class AdminTicketController {

  private final TicketService ticketService;
  private final ResponseFactory responseFactory;

  @Operation(
      summary = "Get tickets list",
      description = "Retrieve paginated list of tickets with filters")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping
  public ResponseEntity<SingleResponse<PageResponse<TicketSummaryResponse>>> getTickets(
      Pageable pageable,
      @RequestParam(required = false) TicketStatus status,
      @RequestParam(required = false) TicketPriority priority,
      @RequestParam(required = false) TicketCategory category,
      @RequestParam(required = false) UUID assigneeStaffId,
      @RequestParam(required = false) Instant fromDate,
      @RequestParam(required = false) Instant toDate,
      @RequestParam(required = false) String search) {
    Page<TicketSummaryResponse> page =
        ticketService.getTickets(
            pageable, status, priority, category, assigneeStaffId, fromDate, toDate, search);
    return responseFactory.successPage(page, "Lấy danh sách sự cố thành công");
  }

  @Operation(summary = "Get ticket detail", description = "Retrieve ticket details by ID")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/{id}")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> getTicketById(@PathVariable UUID id) {
    TicketDetailResponse response = ticketService.getTicketById(id);
    return responseFactory.success(response, "Lấy chi tiết sự cố thành công");
  }

  @Operation(
      summary = "Create ticket",
      description = "Admin creates a new maintenance ticket on behalf of a tenant")
  @PreAuthorize("hasRole('MANAGER')")
  @PostMapping
  public ResponseEntity<SingleResponse<TicketDetailResponse>> createTicket(
      @Valid @RequestBody CreateTicketRequest request) {
    TicketDetailResponse response = ticketService.createTicket(request);
    return responseFactory.success(HttpStatus.CREATED, response, "Tạo sự cố thành công");
  }

  @Operation(
      summary = "Assign ticket to technician",
      description = "Assign a ticket to a technician (TECHNICIAN role)")
  @PreAuthorize("hasRole('MANAGER')")
  @PatchMapping("/{id}/assign")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> assignTicket(
      @PathVariable UUID id, @Valid @RequestBody AssignTicketRequest request) {
    TicketDetailResponse response = ticketService.assignTicket(id, request);
    return responseFactory.success(response, "Phân công sự cố thành công");
  }

  @Operation(summary = "Update ticket", description = "Update ticket details (assignee, deadline)")
  @PreAuthorize("hasRole('MANAGER')")
  @PutMapping("/{id}")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> updateTicket(
      @PathVariable UUID id, @Valid @RequestBody UpdateTicketRequest request) {
    TicketDetailResponse response = ticketService.updateTicket(id, request);
    return responseFactory.success(response, "Cập nhật sự cố thành công");
  }

  @Operation(
      summary = "Update ticket status",
      description = "Update ticket status (UNASSIGNED, ASSIGNED, IN_PROGRESS, COMPLETED)")
  @PreAuthorize("hasRole('MANAGER')")
  @PatchMapping("/{id}/status")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> updateTicketStatus(
      @PathVariable UUID id, @RequestParam TicketStatus status) {
    TicketDetailResponse response = ticketService.updateTicketStatus(id, status);
    return responseFactory.success(response, "Cập nhật trạng thái sự cố thành công");
  }

  @Operation(
      summary = "Add resolution to ticket",
      description = "Add resolution notes and images, optionally mark as completed")
  @PreAuthorize("hasRole('MANAGER')")
  @PatchMapping("/{id}/resolution")
  public ResponseEntity<SingleResponse<TicketDetailResponse>> addResolution(
      @PathVariable UUID id, @Valid @RequestBody UpdateTicketRequest request) {
    TicketDetailResponse response = ticketService.addResolution(id, request);
    return responseFactory.success(response, "Thêm kết quả xử lý thành công");
  }

  @Operation(
      summary = "Stream ticket report image",
      description = "Stream private incident scene photo for manager")
  @PreAuthorize("hasRole('MANAGER')")
  @RequestMapping(
      value = "/{id}/report-image",
      method = {RequestMethod.GET, RequestMethod.HEAD})
  public ResponseEntity<Resource> getReportImage(@PathVariable UUID id, HttpMethod httpMethod) {
    TicketImageContent content = ticketService.loadReportImageForAdmin(id);
    return StreamingResponseUtils.okInline(
        content.resource(),
        content.contentType(),
        content.contentLength(),
        content.downloadFilename(),
        httpMethod);
  }

  @Operation(
      summary = "Stream ticket resolution image",
      description = "Stream private incident resolution photo for manager")
  @PreAuthorize("hasRole('MANAGER')")
  @RequestMapping(
      value = "/{id}/resolution-image",
      method = {RequestMethod.GET, RequestMethod.HEAD})
  public ResponseEntity<Resource> getResolutionImage(@PathVariable UUID id, HttpMethod httpMethod) {
    TicketImageContent content = ticketService.loadResolutionImageForAdmin(id);
    return StreamingResponseUtils.okInline(
        content.resource(),
        content.contentType(),
        content.contentLength(),
        content.downloadFilename(),
        httpMethod);
  }

  @Operation(
      summary = "Upload ticket report image",
      description = "Upload or replace incident scene photo for manager")
  @PreAuthorize("hasRole('MANAGER')")
  @PostMapping(value = "/{id}/report-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<SingleResponse<TicketDetailResponse>> uploadReportImage(
      @PathVariable UUID id, @RequestParam(value = "file", required = false) MultipartFile file) {
    TicketDetailResponse response = ticketService.uploadAdminReportImage(id, file);
    return responseFactory.success(response, "Tải lên ảnh hiện trường sự cố thành công");
  }

  @Operation(
      summary = "Upload ticket resolution image",
      description = "Upload or replace incident resolution photo for manager")
  @PreAuthorize("hasRole('MANAGER')")
  @PostMapping(value = "/{id}/resolution-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<SingleResponse<TicketDetailResponse>> uploadResolutionImage(
      @PathVariable UUID id, @RequestParam(value = "file", required = false) MultipartFile file) {
    TicketDetailResponse response = ticketService.uploadAdminResolutionImage(id, file);
    return responseFactory.success(response, "Tải lên ảnh nghiệm thu sự cố thành công");
  }
}
