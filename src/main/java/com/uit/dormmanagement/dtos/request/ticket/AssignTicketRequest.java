package com.uit.dormmanagement.dtos.request.ticket;

import jakarta.validation.constraints.NotNull;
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
public class AssignTicketRequest {

  @NotNull(message = "Nhân viên xử lý là bắt buộc")
  private UUID assigneeStaffId;
}
