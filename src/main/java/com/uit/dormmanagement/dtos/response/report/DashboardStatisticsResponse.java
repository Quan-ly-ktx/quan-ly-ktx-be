package com.uit.dormmanagement.dtos.response.report;

import java.math.BigDecimal;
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
public class DashboardStatisticsResponse {

  private Long totalTenants;
  private Long activeTenants;
  private Long totalRooms;
  private Long occupiedRooms;
  private Long vacantRooms;
  private Long maintenanceRooms;
  private BigDecimal totalRevenueThisMonth;
  private BigDecimal totalOutstandingDebt;
  private Long openTickets;
  private Long overdueTickets;
  private Long violationsThisMonth;
  private Double occupancyRate;
}
