package com.uit.dormmanagement.dtos.response.violation;

import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import java.math.BigDecimal;
import java.time.Instant;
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
public class ViolationSummaryResponse {

  private UUID id;
  private String violationCode;
  private String tenantName;
  private String tenantCode;
  private String tenantPhone;
  private String issuedByStaffName;
  private LocalDate occurredOn;
  private ViolationType violationType;
  private ViolationLevel level;
  private BigDecimal fineAmount;
  private Instant createdAt;
}
