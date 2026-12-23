package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.response.report.DashboardStatisticsResponse;
import com.uit.dormmanagement.dtos.response.report.OccupancyReportResponse;
import com.uit.dormmanagement.dtos.response.report.RevenueReportResponse;
import com.uit.dormmanagement.dtos.response.report.TenantReportResponse;
import com.uit.dormmanagement.dtos.response.report.TicketReportResponse;
import com.uit.dormmanagement.dtos.response.report.ViolationReportResponse;
import com.uit.dormmanagement.enums.ReportType;
import java.time.LocalDate;
import java.time.YearMonth;

public interface ReportService {

  DashboardStatisticsResponse getDashboardStatistics();

  OccupancyReportResponse getOccupancyReport(Integer floor, YearMonth month);

  RevenueReportResponse getRevenueReport(YearMonth fromMonth, YearMonth toMonth);

  ViolationReportResponse getViolationReport(LocalDate fromDate, LocalDate toDate);

  TicketReportResponse getTicketReport(LocalDate fromDate, LocalDate toDate);

  TenantReportResponse getTenantReport();

  byte[] exportReport(
      ReportType type,
      YearMonth fromMonth,
      YearMonth toMonth,
      LocalDate fromDate,
      LocalDate toDate);
}
