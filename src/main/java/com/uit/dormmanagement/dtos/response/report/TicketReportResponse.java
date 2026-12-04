package com.uit.dormmanagement.dtos.response.report;

import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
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
public class TicketReportResponse {

  private Long totalTickets;
  private Long openTickets;
  private Long inProgressTickets;
  private Long completedTickets;
  private Long overdueTickets;
  private Double averageResolutionTimeHours;
  private List<TicketByCategoryItem> byCategory;
  private List<TicketByPriorityItem> byPriority;
  private List<TicketByStatusItem> byStatus;
  private List<MonthlyTicketItem> byMonth;
  private List<TechnicianWorkloadItem> technicianWorkload;

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class TicketByCategoryItem {
    private TicketCategory category;
    private Long count;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class TicketByPriorityItem {
    private TicketPriority priority;
    private Long count;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class TicketByStatusItem {
    private TicketStatus status;
    private Long count;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class MonthlyTicketItem {
    private String month; // yyyy-MM
    private Long created;
    private Long completed;
    private Long overdue;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class TechnicianWorkloadItem {
    private UUID staffId;
    private String staffName;
    private Long assignedTickets;
    private Long completedTickets;
    private Long overdueTickets;
    private Double completionRate;
  }
}
