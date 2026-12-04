package com.uit.dormmanagement.dtos.response.report;

import com.uit.dormmanagement.enums.ResidentStatus;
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
public class TenantReportResponse {

  private Long totalTenants;
  private Long activeTenants;
  private Long expiringContracts30Days;
  private Long expiringContracts7Days;
  private List<TenantByStatusItem> byStatus;
  private List<TenantByFloorItem> byFloor;
  private List<ContractExpiryItem> upcomingExpiries;

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class TenantByStatusItem {
    private ResidentStatus status;
    private Long count;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class TenantByFloorItem {
    private Integer floor;
    private Long count;
    private BigDecimal averageMonthlyRent;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ContractExpiryItem {
    private UUID tenantId;
    private String tenantName;
    private String tenantCode;
    private String roomNumber;
    private String bedCode;
    private java.time.LocalDate contractEndDate;
    private Integer daysUntilExpiry;
    private BigDecimal monthlyRent;
  }
}
