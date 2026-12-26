package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.uit.dormmanagement.dtos.response.report.DashboardStatisticsResponse;
import com.uit.dormmanagement.dtos.response.report.OccupancyReportResponse;
import com.uit.dormmanagement.dtos.response.report.RevenueReportResponse;
import com.uit.dormmanagement.dtos.response.report.TenantReportResponse;
import com.uit.dormmanagement.dtos.response.report.TicketReportResponse;
import com.uit.dormmanagement.dtos.response.report.ViolationReportResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.Invoice;
import com.uit.dormmanagement.entities.MaintenanceTicket;
import com.uit.dormmanagement.entities.Room;
import com.uit.dormmanagement.entities.StaffProfile;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.Violation;
import com.uit.dormmanagement.enums.BedStatus;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.ReportType;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.InvoiceRepository;
import com.uit.dormmanagement.repositories.MaintenanceTicketRepository;
import com.uit.dormmanagement.repositories.RoomRepository;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.ViolationRepository;
import com.uit.dormmanagement.services.impl.ReportServiceImpl;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

  @Mock private RoomRepository roomRepository;
  @Mock private BedRepository bedRepository;
  @Mock private TenantRepository tenantRepository;
  @Mock private ContractRepository contractRepository;
  @Mock private InvoiceRepository invoiceRepository;
  @Mock private MaintenanceTicketRepository ticketRepository;
  @Mock private ViolationRepository violationRepository;
  @Mock private StaffProfileRepository staffProfileRepository;

  private ReportServiceImpl service;

  @BeforeEach
  void setUp() {
    service =
        new ReportServiceImpl(
            roomRepository,
            bedRepository,
            tenantRepository,
            contractRepository,
            invoiceRepository,
            ticketRepository,
            violationRepository,
            staffProfileRepository);
  }

  private Room room(String code, int floor, short beds, BigDecimal price, Instant archivedAt) {
    return Room.builder()
        .id(UUID.randomUUID())
        .roomNumber(code)
        .floor(floor)
        .genderPolicy(GenderPolicy.MALE)
        .totalBeds(beds)
        .basePrice(price)
        .archivedAt(archivedAt)
        .build();
  }

  private Bed bed(Room room, String code, BedStatus status) {
    return Bed.builder()
        .id(UUID.randomUUID())
        .room(room)
        .bedCode(code)
        .slotKey(room.getRoomNumber() + "-" + code)
        .status(status)
        .build();
  }

  private Tenant tenant(String code, String name, ResidentStatus status) {
    return Tenant.builder()
        .id(UUID.randomUUID())
        .tenantCode(code)
        .fullName(name)
        .gender(GenderPolicy.MALE)
        .idCardNumber("079204000001")
        .phone("0901111222")
        .permanentAddress("TP.HCM")
        .residentStatus(status)
        .build();
  }

  @Test
  @DisplayName(
      "getDashboardStatistics: aggregates rooms, beds, revenue, tickets, violations, and rounded rate")
  void getDashboardStatistics_aggregatesMetrics() {
    Room activeRoom1 = room("P.101", 1, (short) 4, new BigDecimal("1500000"), null);
    Room activeRoom2 = room("P.102", 1, (short) 6, new BigDecimal("1200000"), null);
    Room archivedRoom =
        room(
            "P.103",
            1,
            (short) 4,
            new BigDecimal("1500000"),
            Instant.parse("2026-01-01T00:00:00Z"));
    when(roomRepository.findAll()).thenReturn(List.of(activeRoom1, activeRoom2, archivedRoom));

    when(bedRepository.findAll())
        .thenReturn(
            List.of(
                bed(activeRoom1, "G01", BedStatus.OCCUPIED),
                bed(activeRoom1, "G02", BedStatus.OCCUPIED),
                bed(activeRoom1, "G03", BedStatus.AVAILABLE)));

    when(tenantRepository.count()).thenReturn(15L);
    when(tenantRepository.countByResidentStatus(ResidentStatus.ACTIVE)).thenReturn(12L);

    LocalDate monthStart = YearMonth.now().atDay(1);
    LocalDate monthEnd = YearMonth.now().atEndOfMonth();
    Invoice paidInv =
        Invoice.builder()
            .amount(new BigDecimal("1500000"))
            .status(InvoiceStatus.PAID)
            .billingPeriod(monthStart)
            .build();
    Invoice debtInv =
        Invoice.builder()
            .amount(new BigDecimal("1200000"))
            .status(InvoiceStatus.DEBT)
            .billingPeriod(monthStart)
            .build();
    when(invoiceRepository.findByBillingPeriodBetween(monthStart, monthEnd))
        .thenReturn(List.of(paidInv, debtInv));
    when(invoiceRepository.findByStatus(InvoiceStatus.DEBT)).thenReturn(List.of(debtInv));

    when(ticketRepository.countByStatus(TicketStatus.UNASSIGNED)).thenReturn(3L);
    when(ticketRepository.countByStatus(TicketStatus.ASSIGNED)).thenReturn(4L);
    when(ticketRepository.findByDeadlineAtBeforeAndStatusNot(
            any(Instant.class), eq(TicketStatus.COMPLETED)))
        .thenReturn(List.of(MaintenanceTicket.builder().id(UUID.randomUUID()).build()));

    when(violationRepository.findByOccurredOnBetween(monthStart, monthEnd))
        .thenReturn(
            List.of(
                Violation.builder().id(UUID.randomUUID()).build(),
                Violation.builder().id(UUID.randomUUID()).build()));

    DashboardStatisticsResponse stats = service.getDashboardStatistics();

    assertThat(stats.getTotalTenants()).isEqualTo(15L);
    assertThat(stats.getActiveTenants()).isEqualTo(12L);
    assertThat(stats.getTotalRooms()).isEqualTo(3L);
    assertThat(stats.getOccupiedRooms()).isEqualTo(2L);
    assertThat(stats.getVacantRooms()).isEqualTo(2L);
    assertThat(stats.getMaintenanceRooms()).isEqualTo(0L);
    assertThat(stats.getTotalRevenueThisMonth()).isEqualByComparingTo("2700000");
    assertThat(stats.getTotalOutstandingDebt()).isEqualByComparingTo("1200000");
    assertThat(stats.getOpenTickets()).isEqualTo(7L);
    assertThat(stats.getOverdueTickets()).isEqualTo(1L);
    assertThat(stats.getViolationsThisMonth()).isEqualTo(2L);
    assertThat(stats.getOccupancyRate()).isEqualTo(66.67);
  }

  @Test
  @DisplayName("getDashboardStatistics: returns zeros and 0.0 rate when repositories are empty")
  void getDashboardStatistics_handlesEmptyRepositories() {
    when(roomRepository.findAll()).thenReturn(List.of());
    when(bedRepository.findAll()).thenReturn(List.of());
    when(tenantRepository.count()).thenReturn(0L);
    when(tenantRepository.countByResidentStatus(ResidentStatus.ACTIVE)).thenReturn(0L);
    when(invoiceRepository.findByBillingPeriodBetween(any(), any())).thenReturn(List.of());
    when(invoiceRepository.findByStatus(InvoiceStatus.DEBT)).thenReturn(List.of());
    when(ticketRepository.countByStatus(TicketStatus.UNASSIGNED)).thenReturn(0L);
    when(ticketRepository.countByStatus(TicketStatus.ASSIGNED)).thenReturn(0L);
    when(ticketRepository.findByDeadlineAtBeforeAndStatusNot(any(), eq(TicketStatus.COMPLETED)))
        .thenReturn(List.of());
    when(violationRepository.findByOccurredOnBetween(any(), any())).thenReturn(List.of());

    DashboardStatisticsResponse stats = service.getDashboardStatistics();

    assertThat(stats.getTotalRooms()).isZero();
    assertThat(stats.getTotalRevenueThisMonth()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(stats.getTotalOutstandingDebt()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(stats.getOccupancyRate()).isEqualTo(0.0);
  }

  @Test
  @DisplayName(
      "getOccupancyReport: excludes archived rooms, groups by floor and room type, and supports floor filter")
  void getOccupancyReport_groupsAndFiltersByFloor() {
    Room rFloor2 = room("P.201", 2, (short) 4, new BigDecimal("2000000"), null);
    Room rFloor1Six = room("P.101", 1, (short) 6, new BigDecimal("1500000"), null);
    Room rFloor1Eight = room("P.102", 1, (short) 8, new BigDecimal("1100000"), null);
    Room archived =
        room(
            "P.199",
            1,
            (short) 4,
            new BigDecimal("9999999"),
            Instant.parse("2026-05-01T00:00:00Z"));

    when(roomRepository.findAll()).thenReturn(List.of(rFloor2, rFloor1Six, rFloor1Eight, archived));
    when(bedRepository.findByRoomId(rFloor2.getId()))
        .thenReturn(
            List.of(
                bed(rFloor2, "G01", BedStatus.OCCUPIED),
                bed(rFloor2, "G02", BedStatus.OCCUPIED),
                bed(rFloor2, "G03", BedStatus.AVAILABLE),
                bed(rFloor2, "G04", BedStatus.MAINTENANCE)));
    when(bedRepository.findByRoomId(rFloor1Six.getId()))
        .thenReturn(
            List.of(
                bed(rFloor1Six, "G01", BedStatus.OCCUPIED),
                bed(rFloor1Six, "G02", BedStatus.AVAILABLE)));
    when(bedRepository.findByRoomId(rFloor1Eight.getId())).thenReturn(List.of());

    OccupancyReportResponse report = service.getOccupancyReport(null, YearMonth.of(2026, 12));

    assertThat(report.getTotalRooms()).isEqualTo(3L);
    assertThat(report.getTotalBeds()).isEqualTo(18L);
    assertThat(report.getOccupiedBeds()).isEqualTo(3L);
    assertThat(report.getVacantBeds()).isEqualTo(2L);
    assertThat(report.getMaintenanceBeds()).isEqualTo(1L);
    assertThat(report.getOverallOccupancyRate()).isEqualTo(16.67);

    assertThat(report.getByFloor()).extracting("floor").containsExactly(1, 2);
    assertThat(report.getByRoomType())
        .extracting("roomType")
        .containsExactly("4 giường", "6 giường", "8 giường");
    assertThat(report.getByRoomType().getFirst().getAveragePrice())
        .isEqualByComparingTo("2000000.00");

    // Floor filter
    when(roomRepository.findByFloor(2)).thenReturn(List.of(rFloor2));
    OccupancyReportResponse floor2Report = service.getOccupancyReport(2, null);
    assertThat(floor2Report.getTotalRooms()).isEqualTo(1L);
    assertThat(floor2Report.getOverallOccupancyRate()).isEqualTo(50.0);
    verify(roomRepository).findByFloor(2);

    // Empty rooms
    when(roomRepository.findByFloor(9)).thenReturn(List.of());
    OccupancyReportResponse emptyReport = service.getOccupancyReport(9, null);
    assertThat(emptyReport.getTotalRooms()).isZero();
    assertThat(emptyReport.getOverallOccupancyRate()).isEqualTo(0.0);
    assertThat(emptyReport.getByFloor()).isEmpty();
  }

  @Test
  @DisplayName(
      "getRevenueReport: calculates totals, fills empty months in range, and handles default null range & zero rooms")
  void getRevenueReport_calculatesMonthlyAndDefaultRanges() {
    YearMonth from = YearMonth.of(2026, 10);
    YearMonth to = YearMonth.of(2026, 12);

    Invoice octPaid =
        Invoice.builder()
            .billingPeriod(LocalDate.of(2026, 10, 1))
            .amount(new BigDecimal("2000000"))
            .status(InvoiceStatus.PAID)
            .build();
    Invoice octPending =
        Invoice.builder()
            .billingPeriod(LocalDate.of(2026, 10, 1))
            .amount(new BigDecimal("1000000"))
            .status(InvoiceStatus.PENDING_CONFIRMATION)
            .build();
    Invoice decDebt =
        Invoice.builder()
            .billingPeriod(LocalDate.of(2026, 12, 1))
            .amount(new BigDecimal("1500000"))
            .status(InvoiceStatus.DEBT)
            .build();

    when(invoiceRepository.findByBillingPeriodBetween(from.atDay(1), to.atEndOfMonth()))
        .thenReturn(List.of(octPaid, octPending, decDebt));
    when(roomRepository.findAll())
        .thenReturn(
            List.of(
                room("P.101", 1, (short) 4, BigDecimal.TEN, null),
                room("P.102", 1, (short) 4, BigDecimal.TEN, null),
                room("P.103", 1, (short) 4, BigDecimal.TEN, Instant.now())));

    RevenueReportResponse report = service.getRevenueReport(from, to);

    assertThat(report.getTotalRevenue()).isEqualByComparingTo("4500000");
    assertThat(report.getCollectedRevenue()).isEqualByComparingTo("2000000");
    assertThat(report.getOutstandingDebt()).isEqualByComparingTo("2500000");
    assertThat(report.getAverageRevenuePerRoom()).isEqualByComparingTo("2250000.00");
    assertThat(report.getByMonth())
        .extracting("month")
        .containsExactly("2026-10", "2026-11", "2026-12");
    assertThat(report.getByMonth().get(1).getTotalAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(report.getByMonth().get(1).getInvoiceCount()).isZero();
    assertThat(report.getByStatus()).hasSize(3);

    // Null range -> 12 months default & 0 rooms -> averageRevenuePerRoom = ZERO
    when(invoiceRepository.findByBillingPeriodBetween(any(), any())).thenReturn(List.of());
    when(roomRepository.findAll()).thenReturn(List.of());
    RevenueReportResponse defaultReport = service.getRevenueReport(null, null);
    assertThat(defaultReport.getByMonth()).hasSize(12);
    assertThat(defaultReport.getAverageRevenuePerRoom()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  @DisplayName(
      "getViolationReport: aggregates by type/level/month, caps top violators at 10, and handles null dates")
  void getViolationReport_aggregatesAndCapsTopViolators() {
    LocalDate from = LocalDate.of(2026, 11, 1);
    LocalDate to = LocalDate.of(2026, 12, 31);

    List<Violation> violations = new ArrayList<>();
    // Create 12 tenants; tenant 0 gets 3 violations so it ranks #1
    for (int i = 0; i < 12; i++) {
      Tenant t = tenant("KT" + i, "Tenant " + i, ResidentStatus.ACTIVE);
      int count = (i == 0) ? 3 : 1;
      for (int c = 0; c < count; c++) {
        violations.add(
            Violation.builder()
                .id(UUID.randomUUID())
                .tenant(t)
                .occurredOn(i % 2 == 0 ? LocalDate.of(2026, 11, 15) : LocalDate.of(2026, 12, 10))
                .violationType(i == 0 ? ViolationType.NOISE : ViolationType.LATE_RETURN)
                .level(i == 0 ? ViolationLevel.FINE : ViolationLevel.REMINDER)
                .fineAmount(i == 0 ? new BigDecimal("50000") : BigDecimal.ZERO)
                .build());
      }
    }

    when(violationRepository.findByOccurredOnBetween(from, to)).thenReturn(violations);

    ViolationReportResponse report = service.getViolationReport(from, to);

    assertThat(report.getTotalViolations()).isEqualTo(14L);
    assertThat(report.getTotalFineAmount()).isEqualByComparingTo("150000");
    assertThat(report.getCollectedFineAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(report.getByType()).hasSize(2);
    assertThat(report.getByLevel()).hasSize(2);
    assertThat(report.getByMonth()).extracting("month").containsExactly("2026-11", "2026-12");
    assertThat(report.getTopViolators()).hasSize(10);
    assertThat(report.getTopViolators().getFirst().getTenantCode()).isEqualTo("KT0");
    assertThat(report.getTopViolators().getFirst().getViolationCount()).isEqualTo(3L);
    assertThat(report.getTopViolators().getFirst().getTotalFine()).isEqualByComparingTo("150000");

    // Null dates default -> falls back to [6 months ago day 1 .. today] (7 monthly buckets)
    LocalDate expectedDefaultFrom = LocalDate.now().minusMonths(6).withDayOfMonth(1);
    LocalDate expectedDefaultTo = LocalDate.now();
    when(violationRepository.findByOccurredOnBetween(expectedDefaultFrom, expectedDefaultTo))
        .thenReturn(List.of());
    ViolationReportResponse emptyReport = service.getViolationReport(null, null);
    assertThat(emptyReport.getTotalViolations()).isZero();
    assertThat(emptyReport.getTopViolators()).isEmpty();
    assertThat(emptyReport.getByMonth()).hasSize(7);
    assertThat(emptyReport.getByMonth().getFirst().getMonth())
        .isEqualTo(YearMonth.from(expectedDefaultFrom).toString());
    assertThat(emptyReport.getByMonth().getLast().getMonth())
        .isEqualTo(YearMonth.from(expectedDefaultTo).toString());
    verify(violationRepository).findByOccurredOnBetween(expectedDefaultFrom, expectedDefaultTo);
  }

  @Test
  @DisplayName(
      "getTicketReport: computes statuses, overdue, avg resolution hours, monthly counts, and technician workload")
  void getTicketReport_computesBreakdownsAndWorkload() {
    LocalDate from = LocalDate.of(2026, 11, 1);
    LocalDate to = LocalDate.of(2026, 12, 31);
    ZoneId zone = ZoneId.systemDefault();

    StaffProfile techA = StaffProfile.builder().id(UUID.randomUUID()).fullName("Tech A").build();
    StaffProfile techB = StaffProfile.builder().id(UUID.randomUUID()).fullName("Tech B").build();

    Instant novCreated = LocalDate.of(2026, 11, 10).atTime(10, 0).atZone(zone).toInstant();
    Instant decCreated = LocalDate.of(2026, 12, 5).atTime(10, 0).atZone(zone).toInstant();
    Instant pastDeadline = Instant.now().minus(2, ChronoUnit.DAYS);
    Instant futureDeadline = Instant.now().plus(2, ChronoUnit.DAYS);

    MaintenanceTicket unassignedOverdue =
        MaintenanceTicket.builder()
            .id(UUID.randomUUID())
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.URGENT)
            .status(TicketStatus.UNASSIGNED)
            .assigneeStaff(null)
            .createdAt(novCreated)
            .deadlineAt(pastDeadline)
            .build();
    MaintenanceTicket assignedFuture =
        MaintenanceTicket.builder()
            .id(UUID.randomUUID())
            .category(TicketCategory.WATER)
            .priority(TicketPriority.HIGH)
            .status(TicketStatus.ASSIGNED)
            .assigneeStaff(techA)
            .createdAt(novCreated)
            .deadlineAt(futureDeadline)
            .build();
    MaintenanceTicket inProgressOverdue =
        MaintenanceTicket.builder()
            .id(UUID.randomUUID())
            .category(TicketCategory.INTERNET)
            .priority(TicketPriority.NORMAL)
            .status(TicketStatus.IN_PROGRESS)
            .assigneeStaff(techA)
            .createdAt(decCreated)
            .deadlineAt(pastDeadline)
            .build();
    MaintenanceTicket completed4Hours =
        MaintenanceTicket.builder()
            .id(UUID.randomUUID())
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.HIGH)
            .status(TicketStatus.COMPLETED)
            .assigneeStaff(techB)
            .createdAt(decCreated)
            .resolvedAt(decCreated.plus(4, ChronoUnit.HOURS))
            .deadlineAt(pastDeadline)
            .build();

    when(ticketRepository.findByCreatedAtBetween(any(Instant.class), any(Instant.class)))
        .thenReturn(List.of(unassignedOverdue, assignedFuture, inProgressOverdue, completed4Hours));

    TicketReportResponse report = service.getTicketReport(from, to);

    assertThat(report.getTotalTickets()).isEqualTo(4L);
    assertThat(report.getOpenTickets()).isEqualTo(2L);
    assertThat(report.getInProgressTickets()).isEqualTo(1L);
    assertThat(report.getCompletedTickets()).isEqualTo(1L);
    assertThat(report.getOverdueTickets()).isEqualTo(2L);
    assertThat(report.getAverageResolutionTimeHours()).isEqualTo(4.0);
    assertThat(report.getByCategory())
        .extracting(
            TicketReportResponse.TicketByCategoryItem::getCategory,
            TicketReportResponse.TicketByCategoryItem::getCount)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(TicketCategory.ELECTRIC, 2L),
            org.assertj.core.groups.Tuple.tuple(TicketCategory.WATER, 1L),
            org.assertj.core.groups.Tuple.tuple(TicketCategory.INTERNET, 1L));
    assertThat(report.getByPriority())
        .extracting(
            TicketReportResponse.TicketByPriorityItem::getPriority,
            TicketReportResponse.TicketByPriorityItem::getCount)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(TicketPriority.URGENT, 1L),
            org.assertj.core.groups.Tuple.tuple(TicketPriority.HIGH, 2L),
            org.assertj.core.groups.Tuple.tuple(TicketPriority.NORMAL, 1L));
    assertThat(report.getByStatus())
        .extracting(
            TicketReportResponse.TicketByStatusItem::getStatus,
            TicketReportResponse.TicketByStatusItem::getCount)
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(TicketStatus.UNASSIGNED, 1L),
            org.assertj.core.groups.Tuple.tuple(TicketStatus.ASSIGNED, 1L),
            org.assertj.core.groups.Tuple.tuple(TicketStatus.IN_PROGRESS, 1L),
            org.assertj.core.groups.Tuple.tuple(TicketStatus.COMPLETED, 1L));
    assertThat(report.getByMonth()).extracting("month").containsExactly("2026-11", "2026-12");
    assertThat(report.getTechnicianWorkload()).hasSize(2);
    assertThat(report.getTechnicianWorkload().getFirst().getStaffName()).isEqualTo("Tech A");
    assertThat(report.getTechnicianWorkload().getFirst().getAssignedTickets()).isEqualTo(2L);
    assertThat(report.getTechnicianWorkload().getFirst().getOverdueTickets()).isEqualTo(1L);
    assertThat(report.getTechnicianWorkload().getFirst().getCompletionRate()).isEqualTo(0.0);
    assertThat(report.getTechnicianWorkload().get(1).getStaffName()).isEqualTo("Tech B");
    assertThat(report.getTechnicianWorkload().get(1).getCompletionRate()).isEqualTo(100.0);

    // Null dates & empty tickets -> falls back to [6 months ago day 1 .. today]
    LocalDate expectedDefaultFrom = LocalDate.now().minusMonths(6).withDayOfMonth(1);
    LocalDate expectedDefaultTo = LocalDate.now();
    Instant expectedFromInstant = expectedDefaultFrom.atStartOfDay(zone).toInstant();
    Instant expectedToInstant = expectedDefaultTo.atTime(23, 59, 59).atZone(zone).toInstant();
    when(ticketRepository.findByCreatedAtBetween(expectedFromInstant, expectedToInstant))
        .thenReturn(List.of());
    TicketReportResponse emptyReport = service.getTicketReport(null, null);
    assertThat(emptyReport.getTotalTickets()).isZero();
    assertThat(emptyReport.getAverageResolutionTimeHours()).isEqualTo(0.0);
    assertThat(emptyReport.getByMonth()).hasSize(7);
    assertThat(emptyReport.getByMonth().getFirst().getMonth())
        .isEqualTo(YearMonth.from(expectedDefaultFrom).toString());
    verify(ticketRepository).findByCreatedAtBetween(expectedFromInstant, expectedToInstant);
  }

  @Test
  @DisplayName(
      "getTenantReport: counts statuses, floor averages, and upcoming 7/30-day contract expiries")
  void getTenantReport_aggregatesStatusesFloorsAndExpiries() {
    Tenant active1 = tenant("KT01", "Active 1", ResidentStatus.ACTIVE);
    Tenant active2 = tenant("KT02", "Active 2", ResidentStatus.ACTIVE);
    Tenant checkedOut = tenant("KT03", "Checked Out", ResidentStatus.CHECKED_OUT);
    when(tenantRepository.findAll()).thenReturn(List.of(active1, active2, checkedOut));

    Room floor1 = room("P.101", 1, (short) 4, new BigDecimal("1500000"), null);
    Room floor2 = room("P.201", 2, (short) 4, new BigDecimal("2000000"), null);
    LocalDate today = LocalDate.now();

    Contract expIn3Days =
        Contract.builder()
            .id(UUID.randomUUID())
            .tenant(active1)
            .bed(bed(floor2, "G01", BedStatus.OCCUPIED))
            .originalEndOn(today.plusDays(3))
            .originalMonthlyRent(new BigDecimal("2000000"))
            .status(ContractStatus.ACTIVE)
            .build();
    Contract expIn20Days =
        Contract.builder()
            .id(UUID.randomUUID())
            .tenant(active2)
            .bed(bed(floor1, "G01", BedStatus.OCCUPIED))
            .originalEndOn(today.plusDays(20))
            .originalMonthlyRent(new BigDecimal("1500000"))
            .status(ContractStatus.ACTIVE)
            .build();
    Contract expIn45Days =
        Contract.builder()
            .id(UUID.randomUUID())
            .tenant(active2)
            .bed(bed(floor1, "G02", BedStatus.OCCUPIED))
            .originalEndOn(today.plusDays(45))
            .originalMonthlyRent(new BigDecimal("1700000"))
            .status(ContractStatus.ACTIVE)
            .build();
    Contract alreadyExpiredNoBed =
        Contract.builder()
            .id(UUID.randomUUID())
            .tenant(active1)
            .bed(null)
            .originalEndOn(today.minusDays(1))
            .originalMonthlyRent(new BigDecimal("1000000"))
            .status(ContractStatus.ACTIVE)
            .build();
    Contract nullEndDateContract =
        Contract.builder()
            .id(UUID.randomUUID())
            .tenant(active1)
            .bed(null)
            .originalEndOn(null)
            .originalMonthlyRent(new BigDecimal("1000000"))
            .status(ContractStatus.ACTIVE)
            .build();

    when(contractRepository.findByStatus(ContractStatus.ACTIVE))
        .thenReturn(
            List.of(
                expIn20Days, expIn3Days, expIn45Days, alreadyExpiredNoBed, nullEndDateContract));

    TenantReportResponse report = service.getTenantReport();

    assertThat(report.getTotalTenants()).isEqualTo(3L);
    assertThat(report.getActiveTenants()).isEqualTo(2L);
    assertThat(report.getExpiringContracts30Days()).isEqualTo(2L);
    assertThat(report.getExpiringContracts7Days()).isEqualTo(1L);
    assertThat(report.getByStatus()).hasSize(2);
    assertThat(report.getByFloor()).extracting("floor").containsExactly(1, 2);
    assertThat(report.getByFloor().getFirst().getAverageMonthlyRent())
        .isEqualByComparingTo("1600000.00");
    assertThat(report.getUpcomingExpiries()).extracting("daysUntilExpiry").containsExactly(3, 20);
    assertThat(report.getUpcomingExpiries().getFirst().getRoomNumber()).isEqualTo("P.201");
  }

  @Test
  @DisplayName("exportReport: produces readable XLSX workbooks for all 6 ReportType values")
  void exportReport_generatesValidXlsxForAllReportTypes() throws Exception {
    Room r1 = room("P.101", 1, (short) 4, new BigDecimal("1500000"), null);
    Bed b1 = bed(r1, "G01", BedStatus.OCCUPIED);
    Tenant t1 = tenant("KT01", "Nguyen Van A", ResidentStatus.ACTIVE);
    Contract c1 =
        Contract.builder()
            .id(UUID.randomUUID())
            .tenant(t1)
            .bed(b1)
            .originalEndOn(LocalDate.now().plusDays(5))
            .originalMonthlyRent(new BigDecimal("1500000"))
            .status(ContractStatus.ACTIVE)
            .build();
    Invoice inv1 =
        Invoice.builder()
            .billingPeriod(LocalDate.of(2026, 12, 1))
            .amount(new BigDecimal("1500000"))
            .status(InvoiceStatus.PAID)
            .build();
    Violation v1 =
        Violation.builder()
            .id(UUID.randomUUID())
            .tenant(t1)
            .occurredOn(LocalDate.of(2026, 12, 10))
            .violationType(ViolationType.NOISE)
            .level(ViolationLevel.FINE)
            .fineAmount(new BigDecimal("50000"))
            .build();
    MaintenanceTicket tk1 =
        MaintenanceTicket.builder()
            .id(UUID.randomUUID())
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.HIGH)
            .status(TicketStatus.COMPLETED)
            .createdAt(LocalDate.of(2026, 12, 5).atStartOfDay(ZoneId.systemDefault()).toInstant())
            .resolvedAt(
                LocalDate.of(2026, 12, 5).atTime(2, 0).atZone(ZoneId.systemDefault()).toInstant())
            .build();

    when(roomRepository.findAll()).thenReturn(List.of(r1));
    when(bedRepository.findAll()).thenReturn(List.of(b1));
    when(bedRepository.findByRoomId(r1.getId())).thenReturn(List.of(b1));
    when(tenantRepository.count()).thenReturn(1L);
    when(tenantRepository.countByResidentStatus(ResidentStatus.ACTIVE)).thenReturn(1L);
    when(tenantRepository.findAll()).thenReturn(List.of(t1));
    when(contractRepository.findByStatus(ContractStatus.ACTIVE)).thenReturn(List.of(c1));
    when(invoiceRepository.findByBillingPeriodBetween(any(), any())).thenReturn(List.of(inv1));
    when(invoiceRepository.findByStatus(InvoiceStatus.DEBT)).thenReturn(List.of());
    when(ticketRepository.countByStatus(any())).thenReturn(0L);
    when(ticketRepository.findByDeadlineAtBeforeAndStatusNot(any(), eq(TicketStatus.COMPLETED)))
        .thenReturn(List.of());
    when(ticketRepository.findByCreatedAtBetween(any(), any())).thenReturn(List.of(tk1));
    when(violationRepository.findByOccurredOnBetween(any(), any())).thenReturn(List.of(v1));

    YearMonth dec = YearMonth.of(2026, 12);
    LocalDate decStart = LocalDate.of(2026, 12, 1);
    LocalDate decEnd = LocalDate.of(2026, 12, 31);

    for (ReportType type : ReportType.values()) {
      byte[] bytes = service.exportReport(type, dec, dec, decStart, decEnd);
      assertThat(bytes).isNotEmpty();

      try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
        Sheet sheet = wb.getSheet(type.name());
        assertThat(sheet).as("Expected sheet %s", type.name()).isNotNull();
        Row header = sheet.getRow(0);
        Row firstData = sheet.getRow(1);
        assertThat(header).isNotNull();
        assertThat(firstData).isNotNull();

        // Verify bold font on all header cells
        for (int i = 0; i < header.getLastCellNum(); i++) {
          Cell cell = header.getCell(i);
          Font font = wb.getFontAt(cell.getCellStyle().getFontIndex());
          assertThat(font.getBold())
              .as("Header cell %d in sheet %s should be bold", i, type.name())
              .isTrue();
        }

        switch (type) {
          case DASHBOARD -> {
            assertThat(rowStringValues(header)).containsExactly("Metric", "Value");
            assertThat(firstData.getCell(0).getStringCellValue()).isEqualTo("Total Tenants");
            assertThat(firstData.getCell(1).getStringCellValue()).isEqualTo("1");
            assertThat(sheet.getRow(12).getCell(0).getStringCellValue())
                .isEqualTo("Occupancy Rate (%)");
            assertThat(sheet.getRow(12).getCell(1).getStringCellValue()).isEqualTo("100.0");
          }
          case OCCUPANCY -> {
            assertThat(rowStringValues(header))
                .containsExactly(
                    "Floor",
                    "Total Rooms",
                    "Total Beds",
                    "Occupied Beds",
                    "Vacant Beds",
                    "Occupancy Rate (%)");
            assertThat((int) firstData.getCell(0).getNumericCellValue()).isEqualTo(1);
            assertThat((long) firstData.getCell(1).getNumericCellValue()).isEqualTo(1L);
            assertThat((long) firstData.getCell(2).getNumericCellValue()).isEqualTo(4L);
            assertThat((long) firstData.getCell(3).getNumericCellValue()).isEqualTo(1L);
            assertThat(firstData.getCell(5).getNumericCellValue()).isEqualTo(25.0);
          }
          case REVENUE -> {
            assertThat(rowStringValues(header))
                .containsExactly(
                    "Month",
                    "Total Amount",
                    "Collected Amount",
                    "Outstanding Amount",
                    "Invoice Count");
            assertThat(firstData.getCell(0).getStringCellValue()).isEqualTo("2026-12");
            assertThat(firstData.getCell(1).getStringCellValue()).isEqualTo("1500000");
            assertThat(firstData.getCell(2).getStringCellValue()).isEqualTo("1500000");
            assertThat(firstData.getCell(3).getStringCellValue()).isEqualTo("0");
            assertThat((long) firstData.getCell(4).getNumericCellValue()).isEqualTo(1L);
          }
          case VIOLATIONS -> {
            assertThat(rowStringValues(header)).containsExactly("Month", "Count", "Total Fine");
            assertThat(firstData.getCell(0).getStringCellValue()).isEqualTo("2026-12");
            assertThat((long) firstData.getCell(1).getNumericCellValue()).isEqualTo(1L);
            assertThat(firstData.getCell(2).getStringCellValue()).isEqualTo("50000");
          }
          case TICKETS -> {
            assertThat(rowStringValues(header))
                .containsExactly("Month", "Created", "Completed", "Overdue");
            assertThat(firstData.getCell(0).getStringCellValue()).isEqualTo("2026-12");
            assertThat((long) firstData.getCell(1).getNumericCellValue()).isEqualTo(1L);
            assertThat((long) firstData.getCell(2).getNumericCellValue()).isEqualTo(1L);
            assertThat((long) firstData.getCell(3).getNumericCellValue()).isEqualTo(0L);
          }
          case TENANTS -> {
            assertThat(rowStringValues(header))
                .containsExactly("Floor", "Tenant Count", "Average Monthly Rent");
            assertThat((int) firstData.getCell(0).getNumericCellValue()).isEqualTo(1);
            assertThat((long) firstData.getCell(1).getNumericCellValue()).isEqualTo(1L);
            assertThat(firstData.getCell(2).getStringCellValue()).isEqualTo("1500000.00");
          }
        }
      }
    }
  }

  private List<String> rowStringValues(Row row) {
    List<String> values = new ArrayList<>();
    for (int i = 0; i < row.getLastCellNum(); i++) {
      values.add(row.getCell(i).getStringCellValue());
    }
    return values;
  }

  @Test
  @DisplayName("exportReport: wraps unexpected exceptions in RuntimeException")
  void exportReport_wrapsErrorsInRuntimeException() {
    when(roomRepository.findAll()).thenThrow(new IllegalStateException("DB down"));

    assertThatThrownBy(() -> service.exportReport(ReportType.DASHBOARD, null, null, null, null))
        .isInstanceOf(RuntimeException.class)
        .hasMessage("Failed to export report")
        .hasCauseInstanceOf(IllegalStateException.class);
  }
}
