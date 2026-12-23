package com.uit.dormmanagement.dtos.response.ticket;

import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TicketSummaryResponse {

  private UUID id;
  private String ticketCode;
  private String roomNumber;
  private String bedCode;
  private String reporterName;
  private String reporterPhone;
  private String title;
  private TicketCategory category;
  private TicketPriority priority;
  private TicketStatus status;
  private UUID assigneeStaffId;
  private String assigneeName;
  private Instant deadlineAt;
  private Instant createdAt;
  private Instant resolvedAt;
}
