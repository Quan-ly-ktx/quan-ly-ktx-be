package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.request.ticket.AssignTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CompleteTechnicianTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTenantTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.UpdateTicketRequest;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketImageContent;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

public interface TicketService {

  Page<TicketSummaryResponse> getTickets(
      Pageable pageable,
      TicketStatus status,
      TicketPriority priority,
      TicketCategory category,
      UUID assigneeStaffId,
      Instant fromDate,
      Instant toDate,
      String search);

  TicketDetailResponse getTicketById(UUID ticketId);

  TicketDetailResponse createTicket(CreateTicketRequest request);

  TicketDetailResponse createTenantTicket(
      UUID userId, CreateTenantTicketRequest request, MultipartFile reportImage);

  Page<TicketSummaryResponse> getTenantTickets(UUID userId, Pageable pageable);

  TicketDetailResponse getTenantTicketById(UUID userId, UUID ticketId);

  Page<TicketSummaryResponse> getTechnicianTickets(
      UUID userId, TicketStatus status, Pageable pageable);

  TicketDetailResponse getTechnicianTicketById(UUID userId, UUID ticketId);

  TicketDetailResponse startTechnicianTicket(UUID userId, UUID ticketId);

  TicketDetailResponse completeTechnicianTicket(
      UUID userId, UUID ticketId, CompleteTechnicianTicketRequest request);

  TicketDetailResponse completeTechnicianTicket(
      UUID userId,
      UUID ticketId,
      CompleteTechnicianTicketRequest request,
      MultipartFile resolutionImage);

  TicketDetailResponse uploadAdminReportImage(UUID ticketId, MultipartFile file);

  TicketDetailResponse uploadAdminResolutionImage(UUID ticketId, MultipartFile file);

  TicketDetailResponse uploadTechnicianResolutionImage(
      UUID userId, UUID ticketId, MultipartFile file);

  TicketImageContent loadReportImageForAdmin(UUID ticketId);

  TicketImageContent loadResolutionImageForAdmin(UUID ticketId);

  TicketImageContent loadReportImageForTechnician(UUID userId, UUID ticketId);

  TicketImageContent loadResolutionImageForTechnician(UUID userId, UUID ticketId);

  TicketImageContent loadReportImageForTenant(UUID userId, UUID ticketId);

  TicketImageContent loadResolutionImageForTenant(UUID userId, UUID ticketId);

  TicketDetailResponse assignTicket(UUID ticketId, AssignTicketRequest request);

  TicketDetailResponse updateTicket(UUID ticketId, UpdateTicketRequest request);

  TicketDetailResponse updateTicketStatus(UUID ticketId, TicketStatus status);

  TicketDetailResponse addResolution(UUID ticketId, UpdateTicketRequest request);
}
