package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.dtos.request.ticket.AssignTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTenantTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.UpdateTicketRequest;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.MaintenanceTicket;
import com.uit.dormmanagement.entities.Room;
import com.uit.dormmanagement.entities.StaffProfile;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.TicketErrorCode;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.MaintenanceTicketRepository;
import com.uit.dormmanagement.repositories.RoomRepository;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.services.NotificationService;
import com.uit.dormmanagement.services.StorageService;
import com.uit.dormmanagement.services.TicketCodeGenerator;
import com.uit.dormmanagement.services.TicketService;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements TicketService {

  private final MaintenanceTicketRepository ticketRepository;
  private final RoomRepository roomRepository;
  private final BedRepository bedRepository;
  private final TenantRepository tenantRepository;
  private final ContractRepository contractRepository;
  private final StaffProfileRepository staffProfileRepository;
  private final TicketCodeGenerator ticketCodeGenerator;
  private final NotificationService notificationService;
  private final StorageService storageService;

  private record LockedTicketAggregate(MaintenanceTicket ticket) {}

  private LockedTicketAggregate lockTicket(UUID ticketId) {
    MaintenanceTicket ticket =
        ticketRepository
            .findByIdForUpdate(ticketId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return new LockedTicketAggregate(ticket);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<TicketSummaryResponse> getTickets(
      Pageable pageable,
      TicketStatus status,
      TicketPriority priority,
      TicketCategory category,
      UUID assigneeStaffId,
      Instant fromDate,
      Instant toDate,
      String search) {
    String query = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
    Page<MaintenanceTicket> page =
        ticketRepository.findTicketsWithFilters(
            status, priority, category, assigneeStaffId, fromDate, toDate, query, pageable);
    return page.map(this::toSummaryResponse);
  }

  @Override
  @Transactional(readOnly = true)
  public TicketDetailResponse getTicketById(UUID ticketId) {
    MaintenanceTicket ticket =
        ticketRepository
            .findById(ticketId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return toDetailResponse(ticket);
  }

  @Override
  @Transactional
  public TicketDetailResponse createTicket(CreateTicketRequest request) {
    String ticketCode = generateUniqueTicketCode();

    Room room =
        roomRepository
            .findById(request.getRoomId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.ROOM_NOT_FOUND));

    Bed bed = null;
    if (request.getBedId() != null) {
      bed =
          bedRepository
              .findById(request.getBedId())
              .orElseThrow(() -> new BaseAppException(TicketErrorCode.BED_NOT_FOUND));
      if (!bed.getRoom().getId().equals(room.getId())) {
        throw new BaseAppException(TicketErrorCode.BED_NOT_FOUND);
      }
    }

    Tenant reporterTenant =
        tenantRepository
            .findById(request.getReporterTenantId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.REPORTER_NOT_FOUND));

    StaffProfile assigneeStaff = null;
    if (request.getAssigneeStaffId() != null) {
      assigneeStaff =
          staffProfileRepository
              .findByIdAndUser_Role(request.getAssigneeStaffId(), UserRole.TECHNICIAN)
              .orElseThrow(() -> new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE));
      if (assigneeStaff.getUser().getStatus() != UserStatus.ACTIVE) {
        throw new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE);
      }
    }

    MaintenanceTicket ticket =
        MaintenanceTicket.builder()
            .ticketCode(ticketCode)
            .room(room)
            .bed(bed)
            .reporterTenant(reporterTenant)
            .assigneeStaff(assigneeStaff)
            .title(request.getTitle())
            .description(request.getDescription())
            .category(request.getCategory())
            .priority(request.getPriority())
            .status(TicketStatus.UNASSIGNED)
            .deadlineAt(request.getDeadlineAt())
            .reportImageFileKey(request.getReportImageFileKey())
            .build();

    MaintenanceTicket savedTicket = ticketRepository.save(ticket);

    // Create notification for reporter
    notificationService.createNotification(
        reporterTenant.getId(),
        NotificationEventType.TICKET_CREATED,
        "Đã tạo sự cố mới",
        "Sự cố " + ticketCode + ": " + request.getTitle() + " đã được ghi nhận.",
        "TICKET_CREATED_" + savedTicket.getId());

    log.info("Created ticket {} for room {}", ticketCode, room.getRoomNumber());
    return toDetailResponse(savedTicket);
  }

  @Override
  @Transactional
  public TicketDetailResponse createTenantTicket(
      UUID userId, CreateTenantTicketRequest request, MultipartFile reportImage) {
    Tenant reporterTenant =
        tenantRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.REPORTER_NOT_FOUND));

    Contract activeContract =
        contractRepository
            .findByTenantIdAndStatus(reporterTenant.getId(), ContractStatus.ACTIVE)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TENANT_ROOM_ACCESS_DENIED));

    Bed occupiedBed = activeContract.getBed();
    Room room = occupiedBed.getRoom();
    if (!room.getId().equals(request.getRoomId())
        || (request.getBedId() != null && !occupiedBed.getId().equals(request.getBedId()))) {
      throw new BaseAppException(TicketErrorCode.TENANT_ROOM_ACCESS_DENIED);
    }

    String reportImageFileKey = request.getReportImageFileKey();
    if (reportImage != null && !reportImage.isEmpty()) {
      reportImageFileKey = storageService.uploadFile(reportImage, "tickets");
    }

    CreateTicketRequest adminRequest =
        CreateTicketRequest.builder()
            .roomId(room.getId())
            .bedId(occupiedBed.getId())
            .reporterTenantId(reporterTenant.getId())
            .title(request.getTitle())
            .description(request.getDescription())
            .category(request.getCategory())
            .priority(request.getPriority())
            .reportImageFileKey(reportImageFileKey)
            .build();

    return createTicket(adminRequest);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<TicketSummaryResponse> getTenantTickets(UUID userId, Pageable pageable) {
    Tenant tenant =
        tenantRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.REPORTER_NOT_FOUND));
    return ticketRepository
        .findByReporterTenantId(tenant.getId(), pageable)
        .map(this::toSummaryResponse);
  }

  @Override
  @Transactional(readOnly = true)
  public TicketDetailResponse getTenantTicketById(UUID userId, UUID ticketId) {
    Tenant tenant =
        tenantRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.REPORTER_NOT_FOUND));
    MaintenanceTicket ticket =
        ticketRepository
            .findByIdAndReporterTenantId(ticketId, tenant.getId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return toDetailResponse(ticket);
  }

  @Override
  @Transactional
  public TicketDetailResponse assignTicket(UUID ticketId, AssignTicketRequest request) {
    LockedTicketAggregate aggregate = lockTicket(ticketId);
    MaintenanceTicket ticket = aggregate.ticket();

    if (ticket.getStatus() != TicketStatus.UNASSIGNED
        && ticket.getStatus() != TicketStatus.ASSIGNED) {
      throw new BaseAppException(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);
    }

    StaffProfile assigneeStaff =
        staffProfileRepository
            .findByIdAndUser_Role(request.getAssigneeStaffId(), UserRole.TECHNICIAN)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE));
    if (assigneeStaff.getUser().getStatus() != UserStatus.ACTIVE) {
      throw new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE);
    }

    ticket.setAssigneeStaff(assigneeStaff);
    ticket.setStatus(TicketStatus.ASSIGNED);

    MaintenanceTicket savedTicket = ticketRepository.save(ticket);

    // Notify reporter
    notificationService.createNotification(
        ticket.getReporterTenant().getId(),
        NotificationEventType.TICKET_STATUS_UPDATED,
        "Sự cố đã được phân công",
        "Sự cố "
            + ticket.getTicketCode()
            + " đã được giao cho nhân viên "
            + assigneeStaff.getFullName(),
        "TICKET_ASSIGNED_NOTIFY_" + savedTicket.getId());

    log.info("Assigned ticket {} to staff {}", ticket.getTicketCode(), assigneeStaff.getFullName());
    return toDetailResponse(savedTicket);
  }

  @Override
  @Transactional
  public TicketDetailResponse updateTicket(UUID ticketId, UpdateTicketRequest request) {
    LockedTicketAggregate aggregate = lockTicket(ticketId);
    MaintenanceTicket ticket = aggregate.ticket();

    if (request.getAssigneeStaffId() != null) {
      StaffProfile assigneeStaff =
          staffProfileRepository
              .findByIdAndUser_Role(request.getAssigneeStaffId(), UserRole.TECHNICIAN)
              .orElseThrow(() -> new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE));
      if (assigneeStaff.getUser().getStatus() != UserStatus.ACTIVE) {
        throw new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE);
      }
      ticket.setAssigneeStaff(assigneeStaff);
      if (ticket.getStatus() == TicketStatus.UNASSIGNED) {
        ticket.setStatus(TicketStatus.ASSIGNED);
      }
    }

    if (request.getDeadlineAt() != null) {
      ticket.setDeadlineAt(request.getDeadlineAt());
    }

    MaintenanceTicket savedTicket = ticketRepository.save(ticket);
    return toDetailResponse(savedTicket);
  }

  @Override
  @Transactional
  public TicketDetailResponse updateTicketStatus(UUID ticketId, TicketStatus status) {
    LockedTicketAggregate aggregate = lockTicket(ticketId);
    MaintenanceTicket ticket = aggregate.ticket();

    // Validate status transition
    validateStatusTransition(ticket.getStatus(), status);

    ticket.setStatus(status);
    if (status == TicketStatus.COMPLETED) {
      ticket.setResolvedAt(Instant.now());
    }

    MaintenanceTicket savedTicket = ticketRepository.save(ticket);

    // Notify reporter
    notificationService.createNotification(
        ticket.getReporterTenant().getId(),
        NotificationEventType.TICKET_STATUS_UPDATED,
        "Cập nhật trạng thái sự cố",
        "Sự cố "
            + ticket.getTicketCode()
            + " đã chuyển sang trạng thái: "
            + status.getDisplayName(),
        "TICKET_STATUS_" + savedTicket.getId() + "_" + status.name());

    log.info("Updated ticket {} status to {}", ticket.getTicketCode(), status);
    return toDetailResponse(savedTicket);
  }

  @Override
  @Transactional
  public TicketDetailResponse addResolution(UUID ticketId, UpdateTicketRequest request) {
    LockedTicketAggregate aggregate = lockTicket(ticketId);
    MaintenanceTicket ticket = aggregate.ticket();

    if (ticket.getStatus() == TicketStatus.COMPLETED) {
      throw new BaseAppException(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);
    }

    if (request.getResolutionNotes() != null) {
      ticket.setResolutionNotes(request.getResolutionNotes());
    }
    if (request.getResolutionImageFileKey() != null) {
      ticket.setResolutionImageFileKey(request.getResolutionImageFileKey());
    }
    if (request.getDeadlineAt() != null) {
      ticket.setDeadlineAt(request.getDeadlineAt());
    }

    // If resolution is provided and status is not completed, mark as completed
    if (request.getResolutionNotes() != null && !request.getResolutionNotes().isBlank()) {
      ticket.setStatus(TicketStatus.COMPLETED);
      ticket.setResolvedAt(Instant.now());
    }

    MaintenanceTicket savedTicket = ticketRepository.save(ticket);

    // Notify reporter
    notificationService.createNotification(
        ticket.getReporterTenant().getId(),
        NotificationEventType.TICKET_RESOLVED,
        "Sự cố đã được giải quyết",
        "Sự cố "
            + ticket.getTicketCode()
            + " đã được giải quyết. "
            + (request.getResolutionNotes() != null
                ? "Ghi chú: " + request.getResolutionNotes()
                : ""),
        "TICKET_RESOLVED_" + savedTicket.getId());

    log.info("Added resolution to ticket {}", ticket.getTicketCode());
    return toDetailResponse(savedTicket);
  }

  private void validateStatusTransition(TicketStatus current, TicketStatus next) {
    if (current == TicketStatus.COMPLETED) {
      throw new BaseAppException(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);
    }
    // Valid transitions:
    // UNASSIGNED -> ASSIGNED, IN_PROGRESS
    // ASSIGNED -> IN_PROGRESS, UNASSIGNED
    // IN_PROGRESS -> COMPLETED, ASSIGNED
    // COMPLETED -> (no transitions)
  }

  private String generateUniqueTicketCode() {
    String code;
    int attempts = 0;
    do {
      code = ticketCodeGenerator.generate();
      attempts++;
      if (attempts > 10) {
        throw new IllegalStateException("Unable to generate unique ticket code after 10 attempts");
      }
    } while (ticketRepository.existsByTicketCode(code));
    return code;
  }

  private TicketSummaryResponse toSummaryResponse(MaintenanceTicket ticket) {
    String assigneeName =
        ticket.getAssigneeStaff() != null ? ticket.getAssigneeStaff().getFullName() : null;
    String roomNumber = ticket.getRoom() != null ? ticket.getRoom().getRoomNumber() : null;
    String bedCode = ticket.getBed() != null ? ticket.getBed().getBedCode() : null;

    return TicketSummaryResponse.builder()
        .id(ticket.getId())
        .ticketCode(ticket.getTicketCode())
        .roomNumber(roomNumber)
        .bedCode(bedCode)
        .reporterName(ticket.getReporterTenant().getFullName())
        .reporterPhone(ticket.getReporterTenant().getPhone())
        .title(ticket.getTitle())
        .category(ticket.getCategory())
        .priority(ticket.getPriority())
        .status(ticket.getStatus())
        .assigneeName(assigneeName)
        .deadlineAt(ticket.getDeadlineAt())
        .createdAt(ticket.getCreatedAt())
        .resolvedAt(ticket.getResolvedAt())
        .build();
  }

  private TicketDetailResponse toDetailResponse(MaintenanceTicket ticket) {
    String assigneeName =
        ticket.getAssigneeStaff() != null ? ticket.getAssigneeStaff().getFullName() : null;
    String assigneePhone =
        ticket.getAssigneeStaff() != null ? ticket.getAssigneeStaff().getPhone() : null;
    String roomNumber = ticket.getRoom() != null ? ticket.getRoom().getRoomNumber() : null;
    Integer floor = ticket.getRoom() != null ? ticket.getRoom().getFloor() : null;
    String bedCode = ticket.getBed() != null ? ticket.getBed().getBedCode() : null;

    return TicketDetailResponse.builder()
        .id(ticket.getId())
        .ticketCode(ticket.getTicketCode())
        .roomId(ticket.getRoom() != null ? ticket.getRoom().getId() : null)
        .roomNumber(roomNumber)
        .floor(floor)
        .bedId(ticket.getBed() != null ? ticket.getBed().getId() : null)
        .bedCode(bedCode)
        .reporterTenantId(ticket.getReporterTenant().getId())
        .reporterName(ticket.getReporterTenant().getFullName())
        .reporterPhone(ticket.getReporterTenant().getPhone())
        .reporterIdCard(ticket.getReporterTenant().getIdCardNumber())
        .title(ticket.getTitle())
        .description(ticket.getDescription())
        .category(ticket.getCategory())
        .priority(ticket.getPriority())
        .status(ticket.getStatus())
        .assigneeStaffId(
            ticket.getAssigneeStaff() != null ? ticket.getAssigneeStaff().getId() : null)
        .assigneeName(assigneeName)
        .assigneePhone(assigneePhone)
        .reportImageFileKey(ticket.getReportImageFileKey())
        .deadlineAt(ticket.getDeadlineAt())
        .resolutionNotes(ticket.getResolutionNotes())
        .resolutionImageFileKey(ticket.getResolutionImageFileKey())
        .resolvedAt(ticket.getResolvedAt())
        .createdAt(ticket.getCreatedAt())
        .updatedAt(ticket.getCreatedAt()) // No updatedAt field in entity
        .build();
  }
}
