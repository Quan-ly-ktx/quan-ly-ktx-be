package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.request.ticket.AssignTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.UpdateTicketRequest;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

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

  TicketDetailResponse assignTicket(UUID ticketId, AssignTicketRequest request);

  TicketDetailResponse updateTicket(UUID ticketId, UpdateTicketRequest request);

  TicketDetailResponse updateTicketStatus(UUID ticketId, TicketStatus status);

  TicketDetailResponse addResolution(UUID ticketId, UpdateTicketRequest request);
}
