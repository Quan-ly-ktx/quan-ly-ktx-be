package com.uit.dormmanagement.dtos.request.violation;

import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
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
public class UpdateViolationRequest {

  private LocalDate occurredOn;

  private ViolationType violationType;

  private ViolationLevel level;

  private BigDecimal fineAmount;

  @Size(max = 5000, message = "Ghi chú không được vượt quá 5000 ký tự")
  private String note;
}
