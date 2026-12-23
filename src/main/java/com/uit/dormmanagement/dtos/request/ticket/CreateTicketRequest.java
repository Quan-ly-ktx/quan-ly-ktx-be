package com.uit.dormmanagement.dtos.request.ticket;

import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class CreateTicketRequest {

  @NotNull(message = "Phòng là bắt buộc")
  private UUID roomId;

  private UUID bedId;

  @NotNull(message = "Người báo là bắt buộc")
  private UUID reporterTenantId;

  private UUID assigneeStaffId;

  @NotBlank(message = "Tiêu đề là bắt buộc")
  @Size(max = 255, message = "Tiêu đề không được vượt quá 255 ký tự")
  private String title;

  @NotBlank(message = "Mô tả là bắt buộc")
  @Size(max = 5000, message = "Mô tả không được vượt quá 5000 ký tự")
  private String description;

  @NotNull(message = "Danh mục là bắt buộc")
  private TicketCategory category;

  @NotNull(message = "Mức độ ưu tiên là bắt buộc")
  private TicketPriority priority;

  private Instant deadlineAt;

  private String reportImageFileKey;
}
