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
public class ViolationDetailResponse {

  private UUID id;
  private String violationCode;
  private UUID tenantId;
  private String tenantName;
  private String tenantCode;
  private String tenantPhone;
  private String tenantIdCard;
  private UUID issuedByStaffId;
  private String issuedByStaffName;
  private String issuedByStaffPhone;
  private LocalDate occurredOn;
  private ViolationType violationType;
  private ViolationLevel level;
  private BigDecimal fineAmount;
  private String note;
  private Instant createdAt;
}
