package com.uit.dormmanagement.services.impl;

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
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.Violation;
import com.uit.dormmanagement.enums.BedStatus;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.InvoiceStatus;
import com.uit.dormmanagement.enums.ReportType;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.RoomType;
import com.uit.dormmanagement.enums.TicketStatus;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.InvoiceRepository;
import com.uit.dormmanagement.repositories.MaintenanceTicketRepository;
import com.uit.dormmanagement.repositories.RoomRepository;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.ViolationRepository;
import com.uit.dormmanagement.services.ReportService;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

  private final RoomRepository roomRepository;
  private final BedRepository bedRepository;
  private final TenantRepository tenantRepository;
  private final ContractRepository contractRepository;
  private final InvoiceRepository invoiceRepository;
  private final MaintenanceTicketRepository ticketRepository;
  private final ViolationRepository violationRepository;
  private final StaffProfileRepository staffProfileRepository;

  @Override
  @Transactional(readOnly = true)
  public DashboardStatisticsResponse getDashboardStatistics() {
    LocalDate today = LocalDate.now();
    YearMonth currentMonth = YearMonth.now();
    LocalDate monthStart = currentMonth.atDay(1);
    LocalDate monthEnd = currentMonth.atEndOfMonth();

    // Room statistics
    List<Room> allRooms = roomRepository.findAll();
    long totalRooms = allRooms.size();
    long occupiedRooms = allRooms.stream().filter(r -> r.getArchivedAt() == null).count();
    long maintenanceRooms = 0L; // rooms with all beds in maintenance
    long vacantRooms = occupiedRooms - maintenanceRooms;

    // Bed statistics
    List<Bed> allBeds = bedRepository.findAll();
    long totalBeds = allBeds.size();
    long occupiedBeds = allBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
    long vacantBeds = allBeds.stream().filter(b -> b.getStatus() == BedStatus.AVAILABLE).count();
    long maintenanceBeds =
        allBeds.stream().filter(b -> b.getStatus() == BedStatus.MAINTENANCE).count();

    // Tenant statistics
    long totalTenants = tenantRepository.count();
    long activeTenants = tenantRepository.countByResidentStatus(ResidentStatus.ACTIVE);

    // Revenue statistics
    List<Invoice> invoicesThisMonth =
        invoiceRepository.findByBillingPeriodBetween(monthStart, monthEnd);
    BigDecimal totalRevenueThisMonth =
        invoicesThisMonth.stream().map(Invoice::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal collectedRevenueThisMonth =
        invoicesThisMonth.stream()
            .filter(i -> i.getStatus() == InvoiceStatus.PAID)
            .map(Invoice::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal totalOutstandingDebt =
        invoiceRepository.findByStatus(InvoiceStatus.DEBT).stream()
            .map(Invoice::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    // Ticket statistics
    long openTickets =
        ticketRepository.countByStatus(TicketStatus.UNASSIGNED)
            + ticketRepository.countByStatus(TicketStatus.ASSIGNED);
    long overdueTickets =
        ticketRepository
            .findByDeadlineAtBeforeAndStatusNot(Instant.now(), TicketStatus.COMPLETED)
            .size();

    // Violation statistics
    long violationsThisMonth =
        violationRepository.findByOccurredOnBetween(monthStart, monthEnd).size();

    double occupancyRate = totalBeds > 0 ? (double) occupiedBeds / totalBeds * 100 : 0.0;

    return DashboardStatisticsResponse.builder()
        .totalTenants(totalTenants)
        .activeTenants(activeTenants)
        .totalRooms(totalRooms)
        .occupiedRooms(occupiedRooms)
        .vacantRooms(vacantRooms)
        .maintenanceRooms(maintenanceRooms)
        .totalRevenueThisMonth(totalRevenueThisMonth)
        .totalOutstandingDebt(totalOutstandingDebt)
        .openTickets(openTickets)
        .overdueTickets(overdueTickets)
        .violationsThisMonth(violationsThisMonth)
        .occupancyRate(Math.round(occupancyRate * 100.0) / 100.0)
        .build();
  }

  @Override
  @Transactional(readOnly = true)
  public OccupancyReportResponse getOccupancyReport(Integer floor, YearMonth month) {
    List<Room> rooms = floor != null ? roomRepository.findByFloor(floor) : roomRepository.findAll();
    rooms = rooms.stream().filter(r -> r.getArchivedAt() == null).toList();

    long totalRooms = rooms.size();
    long totalBeds = rooms.stream().mapToLong(Room::getTotalBeds).sum();

    List<Bed> allBeds =
        rooms.stream().flatMap(r -> bedRepository.findByRoomId(r.getId()).stream()).toList();

    long occupiedBeds = allBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
    long vacantBeds = allBeds.stream().filter(b -> b.getStatus() == BedStatus.AVAILABLE).count();
    long maintenanceBeds =
        allBeds.stream().filter(b -> b.getStatus() == BedStatus.MAINTENANCE).count();
    double overallOccupancyRate = totalBeds > 0 ? (double) occupiedBeds / totalBeds * 100 : 0.0;

    // By floor
    Map<Integer, List<Room>> roomsByFloor =
        rooms.stream().collect(Collectors.groupingBy(Room::getFloor));
    List<OccupancyReportResponse.FloorOccupancyItem> byFloor =
        roomsByFloor.entrySet().stream()
            .map(
                entry -> {
                  Integer f = entry.getKey();
                  List<Room> floorRooms = entry.getValue();
                  long floorTotalBeds = floorRooms.stream().mapToLong(Room::getTotalBeds).sum();
                  List<Bed> floorBeds =
                      floorRooms.stream()
                          .flatMap(r -> bedRepository.findByRoomId(r.getId()).stream())
                          .toList();
                  long floorOccupied =
                      floorBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
                  long floorVacant =
                      floorBeds.stream().filter(b -> b.getStatus() == BedStatus.AVAILABLE).count();
                  double floorRate =
                      floorTotalBeds > 0 ? (double) floorOccupied / floorTotalBeds * 100 : 0.0;
                  return OccupancyReportResponse.FloorOccupancyItem.builder()
                      .floor(f)
                      .totalRooms((long) floorRooms.size())
                      .totalBeds(floorTotalBeds)
                      .occupiedBeds(floorOccupied)
                      .vacantBeds(floorVacant)
                      .occupancyRate(Math.round(floorRate * 100.0) / 100.0)
                      .build();
                })
            .sorted(Comparator.comparing(OccupancyReportResponse.FloorOccupancyItem::getFloor))
            .toList();

    // By room type
    Map<RoomType, List<Room>> roomsByType =
        rooms.stream().collect(Collectors.groupingBy(r -> roomTypeOf(r.getTotalBeds())));
    List<OccupancyReportResponse.RoomTypeOccupancyItem> byRoomType =
        roomsByType.entrySet().stream()
            .map(
                entry -> {
                  RoomType type = entry.getKey();
                  List<Room> typeRooms = entry.getValue();
                  long typeTotalBeds = typeRooms.stream().mapToLong(Room::getTotalBeds).sum();
                  List<Bed> typeBeds =
                      typeRooms.stream()
                          .flatMap(r -> bedRepository.findByRoomId(r.getId()).stream())
                          .toList();
                  long typeOccupied =
                      typeBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
                  long typeVacant =
                      typeBeds.stream().filter(b -> b.getStatus() == BedStatus.AVAILABLE).count();
                  double typeRate =
                      typeTotalBeds > 0 ? (double) typeOccupied / typeTotalBeds * 100 : 0.0;
                  BigDecimal avgPrice =
                      typeRooms.stream()
                          .map(Room::getBasePrice)
                          .reduce(BigDecimal.ZERO, BigDecimal::add)
                          .divide(BigDecimal.valueOf(typeRooms.size()), 2, RoundingMode.HALF_UP);
                  return OccupancyReportResponse.RoomTypeOccupancyItem.builder()
                      .roomType(type.getDisplayName())
                      .totalRooms((long) typeRooms.size())
                      .totalBeds(typeTotalBeds)
                      .occupiedBeds(typeOccupied)
                      .vacantBeds(typeVacant)
                      .occupancyRate(Math.round(typeRate * 100.0) / 100.0)
                      .averagePrice(avgPrice)
                      .build();
                })
            .sorted(
                Comparator.comparing(OccupancyReportResponse.RoomTypeOccupancyItem::getRoomType))
            .toList();

    return OccupancyReportResponse.builder()
        .totalRooms(totalRooms)
        .totalBeds(totalBeds)
        .occupiedBeds(occupiedBeds)
        .vacantBeds(vacantBeds)
        .maintenanceBeds(maintenanceBeds)
        .overallOccupancyRate(Math.round(overallOccupancyRate * 100.0) / 100.0)
        .byFloor(byFloor)
        .byRoomType(byRoomType)
        .build();
  }

  @Override
  @Transactional(readOnly = true)
  public RevenueReportResponse getRevenueReport(YearMonth fromMonth, YearMonth toMonth) {
    if (fromMonth == null) fromMonth = YearMonth.now().minusMonths(11);
    if (toMonth == null) toMonth = YearMonth.now();

    LocalDate fromDate = fromMonth.atDay(1);
    LocalDate toDate = toMonth.atEndOfMonth();

    List<Invoice> invoices = invoiceRepository.findByBillingPeriodBetween(fromDate, toDate);

    BigDecimal totalRevenue =
        invoices.stream().map(Invoice::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal collectedRevenue =
        invoices.stream()
            .filter(i -> i.getStatus() == InvoiceStatus.PAID)
            .map(Invoice::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal outstandingDebt =
        invoices.stream()
            .filter(i -> i.getStatus() != InvoiceStatus.PAID)
            .map(Invoice::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    // By month
    Map<YearMonth, List<Invoice>> invoicesByMonth =
        invoices.stream().collect(Collectors.groupingBy(i -> YearMonth.from(i.getBillingPeriod())));
    List<RevenueReportResponse.MonthlyRevenueItem> byMonth = new ArrayList<>();
    YearMonth current = fromMonth;
    while (!current.isAfter(toMonth)) {
      final YearMonth ym = current;
      List<Invoice> monthInvoices = invoicesByMonth.getOrDefault(ym, List.of());
      BigDecimal monthTotal =
          monthInvoices.stream().map(Invoice::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
      BigDecimal monthCollected =
          monthInvoices.stream()
              .filter(i -> i.getStatus() == InvoiceStatus.PAID)
              .map(Invoice::getAmount)
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      byMonth.add(
          RevenueReportResponse.MonthlyRevenueItem.builder()
              .month(ym.toString())
              .totalAmount(monthTotal)
              .collectedAmount(monthCollected)
              .outstandingAmount(monthTotal.subtract(monthCollected))
              .invoiceCount((long) monthInvoices.size())
              .build());
      current = current.plusMonths(1);
    }

    // By status
    List<RevenueReportResponse.RevenueByStatusItem> byStatus =
        invoices.stream()
            .collect(Collectors.groupingBy(i -> i.getStatus().name()))
            .entrySet()
            .stream()
            .map(
                e ->
                    RevenueReportResponse.RevenueByStatusItem.builder()
                        .status(e.getKey())
                        .amount(
                            e.getValue().stream()
                                .map(Invoice::getAmount)
                                .reduce(BigDecimal.ZERO, BigDecimal::add))
                        .count((long) e.getValue().size())
                        .build())
            .toList();

    BigDecimal avgRevenuePerRoom =
        totalRooms() > 0
            ? totalRevenue.divide(BigDecimal.valueOf(totalRooms()), 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

    return RevenueReportResponse.builder()
        .totalRevenue(totalRevenue)
        .collectedRevenue(collectedRevenue)
        .outstandingDebt(outstandingDebt)
        .averageRevenuePerRoom(avgRevenuePerRoom)
        .byMonth(byMonth)
        .byStatus(byStatus)
        .build();
  }

  @Override
  @Transactional(readOnly = true)
  public ViolationReportResponse getViolationReport(LocalDate fromDate, LocalDate toDate) {
    if (fromDate == null) fromDate = LocalDate.now().minusMonths(6).withDayOfMonth(1);
    if (toDate == null) toDate = LocalDate.now();

    List<Violation> violations = violationRepository.findByOccurredOnBetween(fromDate, toDate);

    long totalViolations = violations.size();
    BigDecimal totalFineAmount =
        violations.stream().map(Violation::getFineAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

    // By type
    List<ViolationReportResponse.ViolationByTypeItem> byType =
        violations.stream()
            .collect(Collectors.groupingBy(Violation::getViolationType))
            .entrySet()
            .stream()
            .map(
                e ->
                    ViolationReportResponse.ViolationByTypeItem.builder()
                        .type(e.getKey())
                        .count((long) e.getValue().size())
                        .totalFine(
                            e.getValue().stream()
                                .map(Violation::getFineAmount)
                                .reduce(BigDecimal.ZERO, BigDecimal::add))
                        .build())
            .toList();

    // By level
    List<ViolationReportResponse.ViolationByLevelItem> byLevel =
        violations.stream().collect(Collectors.groupingBy(Violation::getLevel)).entrySet().stream()
            .map(
                e ->
                    ViolationReportResponse.ViolationByLevelItem.builder()
                        .level(e.getKey())
                        .count((long) e.getValue().size())
                        .totalFine(
                            e.getValue().stream()
                                .map(Violation::getFineAmount)
                                .reduce(BigDecimal.ZERO, BigDecimal::add))
                        .build())
            .toList();

    // By month
    Map<YearMonth, List<Violation>> violationsByMonth =
        violations.stream().collect(Collectors.groupingBy(v -> YearMonth.from(v.getOccurredOn())));
    List<ViolationReportResponse.MonthlyViolationItem> byMonth = new ArrayList<>();
    YearMonth current = YearMonth.from(fromDate);
    YearMonth end = YearMonth.from(toDate);
    while (!current.isAfter(end)) {
      final YearMonth ym = current;
      List<Violation> monthViolations = violationsByMonth.getOrDefault(ym, List.of());
      BigDecimal monthFine =
          monthViolations.stream()
              .map(Violation::getFineAmount)
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      byMonth.add(
          ViolationReportResponse.MonthlyViolationItem.builder()
              .month(ym.toString())
              .count((long) monthViolations.size())
              .totalFine(monthFine)
              .build());
      current = current.plusMonths(1);
    }

    // Top violators
    List<ViolationReportResponse.TopViolatorItem> topViolators =
        violations.stream().collect(Collectors.groupingBy(Violation::getTenant)).entrySet().stream()
            .map(
                e ->
                    ViolationReportResponse.TopViolatorItem.builder()
                        .tenantId(e.getKey().getId())
                        .tenantName(e.getKey().getFullName())
                        .tenantCode(e.getKey().getTenantCode())
                        .violationCount((long) e.getValue().size())
                        .totalFine(
                            e.getValue().stream()
                                .map(Violation::getFineAmount)
                                .reduce(BigDecimal.ZERO, BigDecimal::add))
                        .build())
            .sorted(
                Comparator.comparing(ViolationReportResponse.TopViolatorItem::getViolationCount)
                    .reversed())
            .limit(10)
            .toList();

    return ViolationReportResponse.builder()
        .totalViolations(totalViolations)
        .totalFineAmount(totalFineAmount)
        .collectedFineAmount(BigDecimal.ZERO) // Would need payment tracking
        .byType(byType)
        .byLevel(byLevel)
        .byMonth(byMonth)
        .topViolators(topViolators)
        .build();
  }

  @Override
  @Transactional(readOnly = true)
  public TicketReportResponse getTicketReport(LocalDate fromDate, LocalDate toDate) {
    if (fromDate == null) fromDate = LocalDate.now().minusMonths(6).withDayOfMonth(1);
    if (toDate == null) toDate = LocalDate.now();

    Instant fromInstant = fromDate.atStartOfDay(ZoneId.systemDefault()).toInstant();
    Instant toInstant = toDate.atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toInstant();

    List<MaintenanceTicket> tickets =
        ticketRepository.findByCreatedAtBetween(fromInstant, toInstant);

    long totalTickets = tickets.size();
    long openTickets =
        tickets.stream()
            .filter(
                t ->
                    t.getStatus() == TicketStatus.UNASSIGNED
                        || t.getStatus() == TicketStatus.ASSIGNED)
            .count();
    long inProgressTickets =
        tickets.stream().filter(t -> t.getStatus() == TicketStatus.IN_PROGRESS).count();
    long completedTickets =
        tickets.stream().filter(t -> t.getStatus() == TicketStatus.COMPLETED).count();
    long overdueTickets =
        tickets.stream()
            .filter(
                t ->
                    t.getDeadlineAt() != null
                        && t.getDeadlineAt().isBefore(Instant.now())
                        && t.getStatus() != TicketStatus.COMPLETED)
            .count();

    // Average resolution time
    List<MaintenanceTicket> completed =
        tickets.stream()
            .filter(t -> t.getStatus() == TicketStatus.COMPLETED && t.getResolvedAt() != null)
            .toList();
    Double avgResolutionTimeHours =
        completed.isEmpty()
            ? 0.0
            : completed.stream()
                .mapToDouble(t -> Duration.between(t.getCreatedAt(), t.getResolvedAt()).toHours())
                .average()
                .orElse(0.0);

    // By category
    List<TicketReportResponse.TicketByCategoryItem> byCategory =
        tickets.stream()
            .collect(Collectors.groupingBy(MaintenanceTicket::getCategory))
            .entrySet()
            .stream()
            .map(
                e ->
                    TicketReportResponse.TicketByCategoryItem.builder()
                        .category(e.getKey())
                        .count((long) e.getValue().size())
                        .build())
            .toList();

    // By priority
    List<TicketReportResponse.TicketByPriorityItem> byPriority =
        tickets.stream()
            .collect(Collectors.groupingBy(MaintenanceTicket::getPriority))
            .entrySet()
            .stream()
            .map(
                e ->
                    TicketReportResponse.TicketByPriorityItem.builder()
                        .priority(e.getKey())
                        .count((long) e.getValue().size())
                        .build())
            .toList();

    // By status
    List<TicketReportResponse.TicketByStatusItem> byStatus =
        tickets.stream()
            .collect(Collectors.groupingBy(MaintenanceTicket::getStatus))
            .entrySet()
            .stream()
            .map(
                e ->
                    TicketReportResponse.TicketByStatusItem.builder()
                        .status(e.getKey())
                        .count((long) e.getValue().size())
                        .build())
            .toList();

    // By month
    Map<YearMonth, List<MaintenanceTicket>> ticketsByMonth =
        tickets.stream()
            .collect(
                Collectors.groupingBy(
                    t ->
                        YearMonth.from(
                            t.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate())));
    List<TicketReportResponse.MonthlyTicketItem> byMonth = new ArrayList<>();
    YearMonth current = YearMonth.from(fromDate);
    YearMonth end = YearMonth.from(toDate);
    while (!current.isAfter(end)) {
      final YearMonth ym = current;
      List<MaintenanceTicket> monthTickets = ticketsByMonth.getOrDefault(ym, List.of());
      long created = monthTickets.size();
      long completedCount =
          monthTickets.stream().filter(t -> t.getStatus() == TicketStatus.COMPLETED).count();
      long overdue =
          monthTickets.stream()
              .filter(
                  t ->
                      t.getDeadlineAt() != null
                          && t.getDeadlineAt().isBefore(Instant.now())
                          && t.getStatus() != TicketStatus.COMPLETED)
              .count();
      byMonth.add(
          TicketReportResponse.MonthlyTicketItem.builder()
              .month(ym.toString())
              .created(created)
              .completed(completedCount)
              .overdue(overdue)
              .build());
      current = current.plusMonths(1);
    }

    // Technician workload
    Map<UUID, List<MaintenanceTicket>> ticketsByAssignee =
        tickets.stream()
            .filter(t -> t.getAssigneeStaff() != null)
            .collect(Collectors.groupingBy(t -> t.getAssigneeStaff().getId()));
    List<TicketReportResponse.TechnicianWorkloadItem> technicianWorkload =
        ticketsByAssignee.entrySet().stream()
            .map(
                e -> {
                  List<MaintenanceTicket> staffTickets = e.getValue();
                  long assigned = staffTickets.size();
                  long completedCount =
                      staffTickets.stream()
                          .filter(t -> t.getStatus() == TicketStatus.COMPLETED)
                          .count();
                  long overdueCount =
                      staffTickets.stream()
                          .filter(
                              t ->
                                  t.getDeadlineAt() != null
                                      && t.getDeadlineAt().isBefore(Instant.now())
                                      && t.getStatus() != TicketStatus.COMPLETED)
                          .count();
                  double completionRate =
                      assigned > 0 ? (double) completedCount / assigned * 100 : 0.0;
                  String staffName = staffTickets.get(0).getAssigneeStaff().getFullName();
                  return TicketReportResponse.TechnicianWorkloadItem.builder()
                      .staffId(e.getKey())
                      .staffName(staffName)
                      .assignedTickets(assigned)
                      .completedTickets(completedCount)
                      .overdueTickets(overdueCount)
                      .completionRate(Math.round(completionRate * 100.0) / 100.0)
                      .build();
                })
            .sorted(
                Comparator.comparing(
                        TicketReportResponse.TechnicianWorkloadItem::getAssignedTickets)
                    .reversed())
            .toList();

    return TicketReportResponse.builder()
        .totalTickets(totalTickets)
        .openTickets(openTickets)
        .inProgressTickets(inProgressTickets)
        .completedTickets(completedTickets)
        .overdueTickets(overdueTickets)
        .averageResolutionTimeHours(Math.round(avgResolutionTimeHours * 100.0) / 100.0)
        .byCategory(byCategory)
        .byPriority(byPriority)
        .byStatus(byStatus)
        .byMonth(byMonth)
        .technicianWorkload(technicianWorkload)
        .build();
  }

  @Override
  @Transactional(readOnly = true)
  public TenantReportResponse getTenantReport() {
    List<Tenant> allTenants = tenantRepository.findAll();
    long totalTenants = allTenants.size();
    long activeTenants =
        allTenants.stream().filter(t -> t.getResidentStatus() == ResidentStatus.ACTIVE).count();

    // Contracts expiring in 30/7 days
    LocalDate today = LocalDate.now();
    LocalDate thirtyDaysLater = today.plusDays(30);
    LocalDate sevenDaysLater = today.plusDays(7);

    List<Contract> activeContracts = contractRepository.findByStatus(ContractStatus.ACTIVE);
    long expiring30 =
        activeContracts.stream()
            .filter(
                c ->
                    c.getEndDate() != null
                        && !c.getEndDate().isBefore(today)
                        && !c.getEndDate().isAfter(thirtyDaysLater))
            .count();
    long expiring7 =
        activeContracts.stream()
            .filter(
                c ->
                    c.getEndDate() != null
                        && !c.getEndDate().isBefore(today)
                        && !c.getEndDate().isAfter(sevenDaysLater))
            .count();

    // By status
    List<TenantReportResponse.TenantByStatusItem> byStatus =
        allTenants.stream()
            .collect(Collectors.groupingBy(Tenant::getResidentStatus))
            .entrySet()
            .stream()
            .map(
                e ->
                    TenantReportResponse.TenantByStatusItem.builder()
                        .status(e.getKey())
                        .count((long) e.getValue().size())
                        .build())
            .toList();

    // By floor (based on active contract's room)
    Map<Integer, List<Contract>> contractsByFloor =
        activeContracts.stream()
            .filter(c -> c.getBed() != null && c.getBed().getRoom() != null)
            .collect(Collectors.groupingBy(c -> c.getBed().getRoom().getFloor()));
    List<TenantReportResponse.TenantByFloorItem> byFloor =
        contractsByFloor.entrySet().stream()
            .map(
                e -> {
                  Integer floor = e.getKey();
                  List<Contract> floorContracts = e.getValue();
                  BigDecimal avgRent =
                      floorContracts.stream()
                          .map(Contract::getMonthlyRent)
                          .reduce(BigDecimal.ZERO, BigDecimal::add)
                          .divide(
                              BigDecimal.valueOf(floorContracts.size()), 2, RoundingMode.HALF_UP);
                  return TenantReportResponse.TenantByFloorItem.builder()
                      .floor(floor)
                      .count((long) floorContracts.size())
                      .averageMonthlyRent(avgRent)
                      .build();
                })
            .sorted(Comparator.comparing(TenantReportResponse.TenantByFloorItem::getFloor))
            .toList();

    // Upcoming expiries
    List<TenantReportResponse.ContractExpiryItem> upcomingExpiries =
        activeContracts.stream()
            .filter(
                c ->
                    c.getEndDate() != null
                        && !c.getEndDate().isBefore(today)
                        && !c.getEndDate().isAfter(thirtyDaysLater))
            .sorted(Comparator.comparing(Contract::getEndDate))
            .map(
                c -> {
                  Tenant tenant = c.getTenant();
                  String roomNumber =
                      c.getBed() != null && c.getBed().getRoom() != null
                          ? c.getBed().getRoom().getRoomNumber()
                          : null;
                  String bedCode = c.getBed() != null ? c.getBed().getBedCode() : null;
                  int daysUntil = (int) ChronoUnit.DAYS.between(today, c.getEndDate());
                  return TenantReportResponse.ContractExpiryItem.builder()
                      .tenantId(tenant.getId())
                      .tenantName(tenant.getFullName())
                      .tenantCode(tenant.getTenantCode())
                      .roomNumber(roomNumber)
                      .bedCode(bedCode)
                      .contractEndDate(c.getEndDate())
                      .daysUntilExpiry(daysUntil)
                      .monthlyRent(c.getMonthlyRent())
                      .build();
                })
            .toList();

    return TenantReportResponse.builder()
        .totalTenants(totalTenants)
        .activeTenants(activeTenants)
        .expiringContracts30Days(expiring30)
        .expiringContracts7Days(expiring7)
        .byStatus(byStatus)
        .byFloor(byFloor)
        .upcomingExpiries(upcomingExpiries)
        .build();
  }

  @Override
  @Transactional(readOnly = true)
  public byte[] exportReport(
      ReportType type,
      YearMonth fromMonth,
      YearMonth toMonth,
      LocalDate fromDate,
      LocalDate toDate) {
    try (Workbook workbook = new XSSFWorkbook()) {
      Sheet sheet = workbook.createSheet(type.name());
      CellStyle headerStyle = workbook.createCellStyle();
      Font headerFont = workbook.createFont();
      headerFont.setBold(true);
      headerStyle.setFont(headerFont);

      int rowNum = 0;

      switch (type) {
        case DASHBOARD -> exportDashboard(sheet, headerStyle, rowNum);
        case OCCUPANCY -> exportOccupancy(sheet, headerStyle, rowNum, fromMonth);
        case REVENUE -> exportRevenue(sheet, headerStyle, rowNum, fromMonth, toMonth);
        case VIOLATIONS -> exportViolations(sheet, headerStyle, rowNum, fromDate, toDate);
        case TICKETS -> exportTickets(sheet, headerStyle, rowNum, fromDate, toDate);
        case TENANTS -> exportTenants(sheet, headerStyle, rowNum);
      }

      ByteArrayOutputStream bos = new ByteArrayOutputStream();
      workbook.write(bos);
      return bos.toByteArray();
    } catch (Exception e) {
      log.error("Error exporting report: {}", e.getMessage(), e);
      throw new RuntimeException("Failed to export report", e);
    }
  }

  private void exportDashboard(Sheet sheet, CellStyle headerStyle, int rowNum) {
    DashboardStatisticsResponse stats = getDashboardStatistics();
    writeHeader(sheet, headerStyle, rowNum++, "Metric", "Value");
    addRow(sheet, rowNum++, "Total Tenants", stats.getTotalTenants().toString());
    addRow(sheet, rowNum++, "Active Tenants", stats.getActiveTenants().toString());
    addRow(sheet, rowNum++, "Total Rooms", stats.getTotalRooms().toString());
    addRow(sheet, rowNum++, "Occupied Rooms", stats.getOccupiedRooms().toString());
    addRow(sheet, rowNum++, "Vacant Rooms", stats.getVacantRooms().toString());
    addRow(sheet, rowNum++, "Maintenance Rooms", stats.getMaintenanceRooms().toString());
    addRow(
        sheet, rowNum++, "Total Revenue This Month", stats.getTotalRevenueThisMonth().toString());
    addRow(sheet, rowNum++, "Total Outstanding Debt", stats.getTotalOutstandingDebt().toString());
    addRow(sheet, rowNum++, "Open Tickets", stats.getOpenTickets().toString());
    addRow(sheet, rowNum++, "Overdue Tickets", stats.getOverdueTickets().toString());
    addRow(sheet, rowNum++, "Violations This Month", stats.getViolationsThisMonth().toString());
    addRow(sheet, rowNum++, "Occupancy Rate (%)", stats.getOccupancyRate().toString());
  }

  private void exportOccupancy(Sheet sheet, CellStyle headerStyle, int rowNum, YearMonth month) {
    OccupancyReportResponse report = getOccupancyReport(null, month);
    writeHeader(
        sheet,
        headerStyle,
        rowNum++,
        "Floor",
        "Total Rooms",
        "Total Beds",
        "Occupied Beds",
        "Vacant Beds",
        "Occupancy Rate (%)");
    for (OccupancyReportResponse.FloorOccupancyItem item : report.getByFloor()) {
      Row row = sheet.createRow(rowNum++);
      row.createCell(0).setCellValue(item.getFloor());
      row.createCell(1).setCellValue(item.getTotalRooms());
      row.createCell(2).setCellValue(item.getTotalBeds());
      row.createCell(3).setCellValue(item.getOccupiedBeds());
      row.createCell(4).setCellValue(item.getVacantBeds());
      row.createCell(5).setCellValue(item.getOccupancyRate());
    }
  }

  private void exportRevenue(
      Sheet sheet, CellStyle headerStyle, int rowNum, YearMonth fromMonth, YearMonth toMonth) {
    RevenueReportResponse report = getRevenueReport(fromMonth, toMonth);
    writeHeader(
        sheet,
        headerStyle,
        rowNum++,
        "Month",
        "Total Amount",
        "Collected Amount",
        "Outstanding Amount",
        "Invoice Count");
    for (RevenueReportResponse.MonthlyRevenueItem item : report.getByMonth()) {
      Row row = sheet.createRow(rowNum++);
      row.createCell(0).setCellValue(item.getMonth());
      row.createCell(1).setCellValue(item.getTotalAmount().toString());
      row.createCell(2).setCellValue(item.getCollectedAmount().toString());
      row.createCell(3).setCellValue(item.getOutstandingAmount().toString());
      row.createCell(4).setCellValue(item.getInvoiceCount());
    }
  }

  private void exportViolations(
      Sheet sheet, CellStyle headerStyle, int rowNum, LocalDate fromDate, LocalDate toDate) {
    ViolationReportResponse report = getViolationReport(fromDate, toDate);
    writeHeader(sheet, headerStyle, rowNum++, "Month", "Count", "Total Fine");
    for (ViolationReportResponse.MonthlyViolationItem item : report.getByMonth()) {
      Row row = sheet.createRow(rowNum++);
      row.createCell(0).setCellValue(item.getMonth());
      row.createCell(1).setCellValue(item.getCount());
      row.createCell(2).setCellValue(item.getTotalFine().toString());
    }
  }

  private void exportTickets(
      Sheet sheet, CellStyle headerStyle, int rowNum, LocalDate fromDate, LocalDate toDate) {
    TicketReportResponse report = getTicketReport(fromDate, toDate);
    writeHeader(sheet, headerStyle, rowNum++, "Month", "Created", "Completed", "Overdue");
    for (TicketReportResponse.MonthlyTicketItem item : report.getByMonth()) {
      Row row = sheet.createRow(rowNum++);
      row.createCell(0).setCellValue(item.getMonth());
      row.createCell(1).setCellValue(item.getCreated());
      row.createCell(2).setCellValue(item.getCompleted());
      row.createCell(3).setCellValue(item.getOverdue());
    }
  }

  private void exportTenants(Sheet sheet, CellStyle headerStyle, int rowNum) {
    TenantReportResponse report = getTenantReport();
    writeHeader(sheet, headerStyle, rowNum++, "Floor", "Tenant Count", "Average Monthly Rent");
    for (TenantReportResponse.TenantByFloorItem item : report.getByFloor()) {
      Row row = sheet.createRow(rowNum++);
      row.createCell(0).setCellValue(item.getFloor());
      row.createCell(1).setCellValue(item.getCount());
      row.createCell(2).setCellValue(item.getAverageMonthlyRent().toString());
    }
  }

  private void writeHeader(Sheet sheet, CellStyle headerStyle, int rowNum, String... headers) {
    Row headerRow = sheet.createRow(rowNum);
    for (int i = 0; i < headers.length; i++) {
      Cell cell = headerRow.createCell(i);
      cell.setCellValue(headers[i]);
      cell.setCellStyle(headerStyle);
    }
  }

  private void addRow(Sheet sheet, int rowNum, String label, String value) {
    Row row = sheet.createRow(rowNum);
    row.createCell(0).setCellValue(label);
    row.createCell(1).setCellValue(value);
  }

  private long totalRooms() {
    return roomRepository.findAll().stream().filter(r -> r.getArchivedAt() == null).count();
  }

  private RoomType roomTypeOf(short bedCount) {
    return switch (bedCount) {
      case 4 -> RoomType.FOUR_BEDS;
      case 6 -> RoomType.SIX_BEDS;
      default -> RoomType.EIGHT_BEDS;
    };
  }
}
