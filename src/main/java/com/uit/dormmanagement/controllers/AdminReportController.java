package com.uit.dormmanagement.controllers;

import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.base.SingleResponse;
import com.uit.dormmanagement.dtos.response.report.DashboardStatisticsResponse;
import com.uit.dormmanagement.dtos.response.report.OccupancyReportResponse;
import com.uit.dormmanagement.dtos.response.report.RevenueReportResponse;
import com.uit.dormmanagement.dtos.response.report.TenantReportResponse;
import com.uit.dormmanagement.dtos.response.report.TicketReportResponse;
import com.uit.dormmanagement.dtos.response.report.ViolationReportResponse;
import com.uit.dormmanagement.enums.ReportType;
import com.uit.dormmanagement.services.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Reports (Admin)",
    description = "Statistical reports and dashboard endpoints for managers")
@RestController
@RequestMapping("/api/v1/admin/reports")
@RequiredArgsConstructor
public class AdminReportController {

  private final ReportService reportService;
  private final ResponseFactory responseFactory;

  @Operation(
      summary = "Get dashboard statistics",
      description = "Get overview statistics for admin dashboard")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/dashboard")
  public ResponseEntity<SingleResponse<DashboardStatisticsResponse>> getDashboardStatistics() {
    DashboardStatisticsResponse response = reportService.getDashboardStatistics();
    return responseFactory.success(response, "Lấy thống kê tổng quan thành công");
  }

  @Operation(
      summary = "Get occupancy report",
      description = "Get room/bed occupancy statistics by floor and room type")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/occupancy")
  public ResponseEntity<SingleResponse<OccupancyReportResponse>> getOccupancyReport(
      @RequestParam(required = false) Integer floor,
      @RequestParam(required = false) YearMonth month) {
    OccupancyReportResponse response = reportService.getOccupancyReport(floor, month);
    return responseFactory.success(response, "Lấy báo cáo tỷ lệ lấp đầy thành công");
  }

  @Operation(
      summary = "Get revenue report",
      description = "Get revenue statistics by month and status")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/revenue")
  public ResponseEntity<SingleResponse<RevenueReportResponse>> getRevenueReport(
      @RequestParam(required = false) YearMonth fromMonth,
      @RequestParam(required = false) YearMonth toMonth) {
    RevenueReportResponse response = reportService.getRevenueReport(fromMonth, toMonth);
    return responseFactory.success(response, "Lấy báo cáo doanh thu thành công");
  }

  @Operation(
      summary = "Get violation report",
      description = "Get violation statistics by type, level, month, and top violators")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/violations")
  public ResponseEntity<SingleResponse<ViolationReportResponse>> getViolationReport(
      @RequestParam(required = false) LocalDate fromDate,
      @RequestParam(required = false) LocalDate toDate) {
    ViolationReportResponse response = reportService.getViolationReport(fromDate, toDate);
    return responseFactory.success(response, "Lấy báo cáo vi phạm thành công");
  }

  @Operation(
      summary = "Get ticket report",
      description =
          "Get maintenance ticket statistics by category, priority, status, month, and technician workload")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/tickets")
  public ResponseEntity<SingleResponse<TicketReportResponse>> getTicketReport(
      @RequestParam(required = false) LocalDate fromDate,
      @RequestParam(required = false) LocalDate toDate) {
    TicketReportResponse response = reportService.getTicketReport(fromDate, toDate);
    return responseFactory.success(response, "Lấy báo cáo sự cố thành công");
  }

  @Operation(
      summary = "Get tenant report",
      description = "Get tenant statistics by status, floor, and upcoming contract expiries")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/tenants")
  public ResponseEntity<SingleResponse<TenantReportResponse>> getTenantReport() {
    TenantReportResponse response = reportService.getTenantReport();
    return responseFactory.success(response, "Lấy báo cáo khách thuê thành công");
  }

  @Operation(
      summary = "Export report to Excel",
      description = "Export selected report as Excel file")
  @PreAuthorize("hasRole('MANAGER')")
  @GetMapping("/export")
  public ResponseEntity<Resource> exportReport(
      @RequestParam ReportType type,
      @RequestParam(required = false) YearMonth fromMonth,
      @RequestParam(required = false) YearMonth toMonth,
      @RequestParam(required = false) LocalDate fromDate,
      @RequestParam(required = false) LocalDate toDate) {
    byte[] excelData = reportService.exportReport(type, fromMonth, toMonth, fromDate, toDate);
    String filename = "%s-%s.xlsx".formatted(type.name().toLowerCase(), LocalDate.now());

    ByteArrayResource resource = new ByteArrayResource(excelData);
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .contentLength(excelData.length)
        .body(resource);
  }
}
