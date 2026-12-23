package com.uit.dormmanagement.dtos.request.violation;

import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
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
public class CreateViolationRequest {

  @NotNull(message = "Khách thuê là bắt buộc")
  private UUID tenantId;

  @NotNull(message = "Nhân viên lập biên bản là bắt buộc")
  private UUID issuedByStaffId;

  @NotNull(message = "Ngày vi phạm là bắt buộc")
  private LocalDate occurredOn;

  @NotNull(message = "Loại vi phạm là bắt buộc")
  private ViolationType violationType;

  @NotNull(message = "Mức độ vi phạm là bắt buộc")
  private ViolationLevel level;

  private BigDecimal fineAmount;

  @Size(max = 5000, message = "Ghi chú không được vượt quá 5000 ký tự")
  private String note;
}
