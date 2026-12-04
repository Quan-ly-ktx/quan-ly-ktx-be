package com.uit.dormmanagement.dtos.response.report;

import java.math.BigDecimal;
import java.util.List;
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
public class RevenueReportResponse {

  private BigDecimal totalRevenue;
  private BigDecimal collectedRevenue;
  private BigDecimal outstandingDebt;
  private BigDecimal averageRevenuePerRoom;
  private List<MonthlyRevenueItem> byMonth;
  private List<RevenueByStatusItem> byStatus;

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class MonthlyRevenueItem {
    private String month; // yyyy-MM
    private BigDecimal totalAmount;
    private BigDecimal collectedAmount;
    private BigDecimal outstandingAmount;
    private Long invoiceCount;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class RevenueByStatusItem {
    private String status;
    private BigDecimal amount;
    private Long count;
  }
}
