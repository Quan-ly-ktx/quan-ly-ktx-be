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
public class TicketDetailResponse {

  private UUID id;
  private String ticketCode;
  private UUID roomId;
  private String roomNumber;
  private Integer floor;
  private UUID bedId;
  private String bedCode;
  private UUID reporterTenantId;
  private String reporterName;
  private String reporterPhone;
  private String reporterIdCard;
  private String title;
  private String description;
  private TicketCategory category;
  private TicketPriority priority;
  private TicketStatus status;
  private UUID assigneeStaffId;
  private String assigneeName;
  private String assigneePhone;
  private String reportImageFileKey;
  private String reportImageUrl;
  private Instant deadlineAt;
  private String resolutionNotes;
  private String resolutionImageFileKey;
  private String resolutionImageUrl;
  private Instant resolvedAt;
  private Instant createdAt;
  private Instant updatedAt;
}
