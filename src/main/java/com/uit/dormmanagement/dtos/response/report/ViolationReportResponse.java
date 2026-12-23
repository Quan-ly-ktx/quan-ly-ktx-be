package com.uit.dormmanagement.dtos.response.report;

import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import java.math.BigDecimal;
import java.util.List;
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
public class ViolationReportResponse {

  private Long totalViolations;
  private BigDecimal totalFineAmount;
  private BigDecimal collectedFineAmount;
  private List<ViolationByTypeItem> byType;
  private List<ViolationByLevelItem> byLevel;
  private List<MonthlyViolationItem> byMonth;
  private List<TopViolatorItem> topViolators;

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ViolationByTypeItem {
    private ViolationType type;
    private Long count;
    private BigDecimal totalFine;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ViolationByLevelItem {
    private ViolationLevel level;
    private Long count;
    private BigDecimal totalFine;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class MonthlyViolationItem {
    private String month; // yyyy-MM
    private Long count;
    private BigDecimal totalFine;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class TopViolatorItem {
    private UUID tenantId;
    private String tenantName;
    private String tenantCode;
    private Long violationCount;
    private BigDecimal totalFine;
  }
}
