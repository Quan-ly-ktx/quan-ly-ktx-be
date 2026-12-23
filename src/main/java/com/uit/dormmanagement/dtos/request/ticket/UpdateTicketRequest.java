package com.uit.dormmanagement.dtos.request.ticket;

import com.uit.dormmanagement.enums.TicketStatus;
import jakarta.validation.constraints.Size;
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
public class UpdateTicketRequest {

  private UUID assigneeStaffId;

  private TicketStatus status;

  @Size(max = 5000, message = "Ghi chú giải quyết không được vượt quá 5000 ký tự")
  private String resolutionNotes;

  private Instant deadlineAt;

  private String resolutionImageFileKey;
}
