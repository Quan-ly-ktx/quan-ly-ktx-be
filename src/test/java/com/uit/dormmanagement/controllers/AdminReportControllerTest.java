package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.report.DashboardStatisticsResponse;
import com.uit.dormmanagement.dtos.response.report.OccupancyReportResponse;
import com.uit.dormmanagement.dtos.response.report.RevenueReportResponse;
import com.uit.dormmanagement.dtos.response.report.TenantReportResponse;
import com.uit.dormmanagement.dtos.response.report.TicketReportResponse;
import com.uit.dormmanagement.dtos.response.report.ViolationReportResponse;
import com.uit.dormmanagement.enums.ReportType;
import com.uit.dormmanagement.exceptions.AppExceptionHandler;
import com.uit.dormmanagement.services.ReportService;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class AdminReportControllerTest {

  private static final String XLSX_MIME =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  @Mock private ReportService reportService;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();

  @BeforeEach
  void setUp() {
    AdminReportController controller = new AdminReportController(reportService, responseFactory);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();
  }

  @Test
  @DisplayName("GET /api/v1/admin/reports/dashboard: returns dashboard statistics envelope")
  void getDashboardStatistics_returnsEnvelope() throws Exception {
    DashboardStatisticsResponse stats =
        DashboardStatisticsResponse.builder()
            .totalTenants(20L)
            .activeTenants(18L)
            .totalRooms(10L)
            .occupiedRooms(10L)
            .vacantRooms(10L)
            .maintenanceRooms(0L)
            .totalRevenueThisMonth(new BigDecimal("30000000"))
            .totalOutstandingDebt(new BigDecimal("4500000"))
            .openTickets(3L)
            .overdueTickets(1L)
            .violationsThisMonth(2L)
            .occupancyRate(75.5)
            .build();
    when(reportService.getDashboardStatistics()).thenReturn(stats);

    mockMvc
        .perform(get("/api/v1/admin/reports/dashboard"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Lấy thống kê tổng quan thành công"))
        .andExpect(jsonPath("$.data.totalTenants").value(20))
        .andExpect(jsonPath("$.data.activeTenants").value(18))
        .andExpect(jsonPath("$.data.totalRevenueThisMonth").value(30000000))
        .andExpect(jsonPath("$.data.occupancyRate").value(75.5));
  }

  @Test
  @DisplayName("GET /api/v1/admin/reports/occupancy: supports default and floor/month params")
  void getOccupancyReport_supportsDefaultAndFilteredParams() throws Exception {
    OccupancyReportResponse report =
        OccupancyReportResponse.builder()
            .totalRooms(5L)
            .totalBeds(24L)
            .occupiedBeds(18L)
            .vacantBeds(5L)
            .maintenanceBeds(1L)
            .overallOccupancyRate(75.0)
            .byFloor(List.of())
            .byRoomType(List.of())
            .build();
    when(reportService.getOccupancyReport(null, null)).thenReturn(report);
    when(reportService.getOccupancyReport(2, YearMonth.of(2026, 12))).thenReturn(report);

    mockMvc
        .perform(get("/api/v1/admin/reports/occupancy"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy báo cáo tỷ lệ lấp đầy thành công"))
        .andExpect(jsonPath("$.data.overallOccupancyRate").value(75.0));

    mockMvc
        .perform(
            get("/api/v1/admin/reports/occupancy").param("floor", "2").param("month", "2026-12"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.occupiedBeds").value(18));

    verify(reportService).getOccupancyReport(null, null);
    verify(reportService).getOccupancyReport(2, YearMonth.of(2026, 12));
  }

  @Test
  @DisplayName("GET /api/v1/admin/reports/revenue: supports default and explicit YearMonth range")
  void getRevenueReport_supportsDefaultAndExplicitRange() throws Exception {
    RevenueReportResponse report =
        RevenueReportResponse.builder()
            .totalRevenue(new BigDecimal("10000000"))
            .collectedRevenue(new BigDecimal("8000000"))
            .outstandingDebt(new BigDecimal("2000000"))
            .averageRevenuePerRoom(new BigDecimal("2000000.00"))
            .byMonth(List.of())
            .byStatus(List.of())
            .build();
    when(reportService.getRevenueReport(null, null)).thenReturn(report);
    when(reportService.getRevenueReport(YearMonth.of(2026, 1), YearMonth.of(2026, 12)))
        .thenReturn(report);

    mockMvc
        .perform(get("/api/v1/admin/reports/revenue"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy báo cáo doanh thu thành công"))
        .andExpect(jsonPath("$.data.collectedRevenue").value(8000000));

    mockMvc
        .perform(
            get("/api/v1/admin/reports/revenue")
                .param("fromMonth", "2026-01")
                .param("toMonth", "2026-12"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalRevenue").value(10000000));
  }

  @Test
  @DisplayName("GET /api/v1/admin/reports/violations: supports default and date range params")
  void getViolationReport_supportsDefaultAndDateRange() throws Exception {
    ViolationReportResponse report =
        ViolationReportResponse.builder()
            .totalViolations(5L)
            .totalFineAmount(new BigDecimal("300000"))
            .collectedFineAmount(BigDecimal.ZERO)
            .byType(List.of())
            .byLevel(List.of())
            .byMonth(List.of())
            .topViolators(List.of())
            .build();
    when(reportService.getViolationReport(null, null)).thenReturn(report);
    when(reportService.getViolationReport(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
        .thenReturn(report);

    mockMvc
        .perform(get("/api/v1/admin/reports/violations"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy báo cáo vi phạm thành công"))
        .andExpect(jsonPath("$.data.totalViolations").value(5));

    mockMvc
        .perform(
            get("/api/v1/admin/reports/violations")
                .param("fromDate", "2026-01-01")
                .param("toDate", "2026-12-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalFineAmount").value(300000));
  }

  @Test
  @DisplayName("GET /api/v1/admin/reports/tickets: supports default and date range params")
  void getTicketReport_supportsDefaultAndDateRange() throws Exception {
    TicketReportResponse report =
        TicketReportResponse.builder()
            .totalTickets(12L)
            .openTickets(3L)
            .inProgressTickets(2L)
            .completedTickets(7L)
            .overdueTickets(1L)
            .averageResolutionTimeHours(6.5)
            .byCategory(List.of())
            .byPriority(List.of())
            .byStatus(List.of())
            .byMonth(List.of())
            .technicianWorkload(List.of())
            .build();
    when(reportService.getTicketReport(null, null)).thenReturn(report);
    when(reportService.getTicketReport(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 12, 31)))
        .thenReturn(report);

    mockMvc
        .perform(get("/api/v1/admin/reports/tickets"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy báo cáo sự cố thành công"))
        .andExpect(jsonPath("$.data.completedTickets").value(7));

    mockMvc
        .perform(
            get("/api/v1/admin/reports/tickets")
                .param("fromDate", "2026-06-01")
                .param("toDate", "2026-12-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.averageResolutionTimeHours").value(6.5));
  }

  @Test
  @DisplayName("GET /api/v1/admin/reports/tenants: returns tenant report envelope")
  void getTenantReport_returnsEnvelope() throws Exception {
    TenantReportResponse report =
        TenantReportResponse.builder()
            .totalTenants(30L)
            .activeTenants(25L)
            .expiringContracts30Days(4L)
            .expiringContracts7Days(1L)
            .byStatus(List.of())
            .byFloor(List.of())
            .upcomingExpiries(List.of())
            .build();
    when(reportService.getTenantReport()).thenReturn(report);

    mockMvc
        .perform(get("/api/v1/admin/reports/tenants"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy báo cáo khách thuê thành công"))
        .andExpect(jsonPath("$.data.activeTenants").value(25))
        .andExpect(jsonPath("$.data.expiringContracts30Days").value(4));
  }

  @Test
  @DisplayName(
      "GET /api/v1/admin/reports/export: streams XLSX attachment with headers and returns 400 on missing/invalid type")
  void exportReport_streamsAttachmentAndValidatesType() throws Exception {
    byte[] payload = new byte[] {0x50, 0x4B, 0x03, 0x04, 0x14, 0x00};
    when(reportService.exportReport(
            ReportType.REVENUE, YearMonth.of(2026, 1), YearMonth.of(2026, 12), null, null))
        .thenReturn(payload);

    String expectedFilename = "revenue-" + LocalDate.now() + ".xlsx";

    mockMvc
        .perform(
            get("/api/v1/admin/reports/export")
                .param("type", "REVENUE")
                .param("fromMonth", "2026-01")
                .param("toMonth", "2026-12"))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"" + expectedFilename + "\""))
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, XLSX_MIME))
        .andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, payload.length))
        .andExpect(content().bytes(payload));

    // Missing required type -> 400 WEB_400
    mockMvc
        .perform(get("/api/v1/admin/reports/export"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400"));

    // Invalid enum type -> 400 WEB_400
    mockMvc
        .perform(get("/api/v1/admin/reports/export").param("type", "UNKNOWN_TYPE"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400"));
  }

  @Test
  @DisplayName("All AdminReportController endpoints enforce MANAGER role via @PreAuthorize")
  void allEndpoints_requireManagerRole() throws Exception {
    List<Method> endpoints =
        List.of(
            AdminReportController.class.getMethod("getDashboardStatistics"),
            AdminReportController.class.getMethod(
                "getOccupancyReport", Integer.class, YearMonth.class),
            AdminReportController.class.getMethod(
                "getRevenueReport", YearMonth.class, YearMonth.class),
            AdminReportController.class.getMethod(
                "getViolationReport", LocalDate.class, LocalDate.class),
            AdminReportController.class.getMethod(
                "getTicketReport", LocalDate.class, LocalDate.class),
            AdminReportController.class.getMethod("getTenantReport"),
            AdminReportController.class.getMethod(
                "exportReport",
                ReportType.class,
                YearMonth.class,
                YearMonth.class,
                LocalDate.class,
                LocalDate.class));

    for (Method method : endpoints) {
      PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
      assertThat(annotation).as("Missing @PreAuthorize on %s", method.getName()).isNotNull();
      assertThat(annotation.value()).isEqualTo("hasRole('MANAGER')");
    }

    verifyNoInteractions(reportService);
  }
}
