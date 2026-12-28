package com.uit.dormmanagement.services.impl;

import com.uit.dormmanagement.dtos.request.ticket.AssignTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CompleteTechnicianTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTenantTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.UpdateTicketRequest;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketImageContent;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.entities.Bed;
import com.uit.dormmanagement.entities.Contract;
import com.uit.dormmanagement.entities.MaintenanceTicket;
import com.uit.dormmanagement.entities.Room;
import com.uit.dormmanagement.entities.StaffProfile;
import com.uit.dormmanagement.entities.Tenant;
import com.uit.dormmanagement.entities.TicketReplacementPart;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.ObjectStorageNotFoundException;
import com.uit.dormmanagement.exceptions.error.SystemErrorCode;
import com.uit.dormmanagement.exceptions.error.TicketErrorCode;
import com.uit.dormmanagement.repositories.BedRepository;
import com.uit.dormmanagement.repositories.ContractRepository;
import com.uit.dormmanagement.repositories.MaintenanceTicketRepository;
import com.uit.dormmanagement.repositories.RoomRepository;
import com.uit.dormmanagement.repositories.StaffProfileRepository;
import com.uit.dormmanagement.repositories.TenantRepository;
import com.uit.dormmanagement.repositories.TicketReplacementPartRepository;
import com.uit.dormmanagement.services.NotificationService;
import com.uit.dormmanagement.services.PrivateObjectStorage;
import com.uit.dormmanagement.services.StoredObjectContent;
import com.uit.dormmanagement.services.TicketCodeGenerator;
import com.uit.dormmanagement.services.TicketService;
import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements TicketService {

  private static final long MAX_REPORT_IMAGE_FILE_SIZE = 5L * 1024 * 1024;
  private static final String REPORT_IMAGE_KEY_PREFIX = "tickets/";
  private static final String RESOLUTION_IMAGE_KEY_PREFIX = "tickets/resolutions/";

  private enum ViewerScope {
    ADMIN,
    TECHNICIAN,
    TENANT
  }

  public static String adminReportImagePath(UUID ticketId) {
    return "/api/v1/admin/tickets/" + ticketId + "/report-image";
  }

  public static String adminResolutionImagePath(UUID ticketId) {
    return "/api/v1/admin/tickets/" + ticketId + "/resolution-image";
  }

  public static String technicianReportImagePath(UUID ticketId) {
    return "/api/v1/technician/tickets/" + ticketId + "/report-image";
  }

  public static String technicianResolutionImagePath(UUID ticketId) {
    return "/api/v1/technician/tickets/" + ticketId + "/resolution-image";
  }

  public static String tenantReportImagePath(UUID ticketId) {
    return "/api/v1/tenant/tickets/" + ticketId + "/report-image";
  }

  public static String tenantResolutionImagePath(UUID ticketId) {
    return "/api/v1/tenant/tickets/" + ticketId + "/resolution-image";
  }

  private static final Map<String, String> EXTENSION_TO_MIME =
      Map.of(
          "jpg", MediaType.IMAGE_JPEG_VALUE,
          "jpeg", MediaType.IMAGE_JPEG_VALUE,
          "png", MediaType.IMAGE_PNG_VALUE,
          "webp", "image/webp");

  private static final Map<String, Set<String>> EXTENSION_TO_ALLOWED_DECLARED_MIMES =
      Map.of(
          "jpg", Set.of("image/jpeg", "image/pjpeg"),
          "jpeg", Set.of("image/jpeg", "image/pjpeg"),
          "png", Set.of("image/png"),
          "webp", Set.of("image/webp"));

  private final MaintenanceTicketRepository ticketRepository;
  private final RoomRepository roomRepository;
  private final BedRepository bedRepository;
  private final TenantRepository tenantRepository;
  private final ContractRepository contractRepository;
  private final StaffProfileRepository staffProfileRepository;
  private final TicketReplacementPartRepository replacementPartRepository;
  private final TicketCodeGenerator ticketCodeGenerator;
  private final NotificationService notificationService;
  private final PrivateObjectStorage privateObjectStorage;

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
    return toDetailResponse(ticket, ViewerScope.ADMIN);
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
    return toDetailResponse(savedTicket, ViewerScope.ADMIN);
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
      reportImageFileKey = uploadTicketImageToPrivateStorage(reportImage, REPORT_IMAGE_KEY_PREFIX);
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

    TicketDetailResponse adminDetail = createTicket(adminRequest);
    if (adminDetail.getId() != null) {
      if (adminDetail.getReportImageFileKey() != null
          && !adminDetail.getReportImageFileKey().isBlank()) {
        adminDetail.setReportImageUrl(tenantReportImagePath(adminDetail.getId()));
      }
      if (adminDetail.getResolutionImageFileKey() != null
          && !adminDetail.getResolutionImageFileKey().isBlank()) {
        adminDetail.setResolutionImageUrl(tenantResolutionImagePath(adminDetail.getId()));
      }
    }
    return adminDetail;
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
    return toDetailResponse(ticket, ViewerScope.TENANT);
  }

  private StaffProfile resolveTechnicianByUserId(UUID userId) {
    StaffProfile staff =
        staffProfileRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE));
    if (staff.getUser() == null
        || staff.getUser().getRole() != UserRole.TECHNICIAN
        || staff.getUser().getStatus() != UserStatus.ACTIVE) {
      throw new BaseAppException(TicketErrorCode.INVALID_ASSIGNEE);
    }
    return staff;
  }

  @Override
  @Transactional(readOnly = true)
  public Page<TicketSummaryResponse> getTechnicianTickets(
      UUID userId, TicketStatus status, Pageable pageable) {
    StaffProfile staff = resolveTechnicianByUserId(userId);
    Page<MaintenanceTicket> page =
        status != null
            ? ticketRepository.findByAssigneeStaffIdAndStatus(staff.getId(), status, pageable)
            : ticketRepository.findByAssigneeStaffId(staff.getId(), pageable);
    return page.map(this::toSummaryResponse);
  }

  @Override
  @Transactional(readOnly = true)
  public TicketDetailResponse getTechnicianTicketById(UUID userId, UUID ticketId) {
    StaffProfile staff = resolveTechnicianByUserId(userId);
    MaintenanceTicket ticket =
        ticketRepository
            .findByIdAndAssigneeStaffId(ticketId, staff.getId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return toDetailResponse(ticket, ViewerScope.TECHNICIAN);
  }

  @Override
  @Transactional
  public TicketDetailResponse startTechnicianTicket(UUID userId, UUID ticketId) {
    StaffProfile staff = resolveTechnicianByUserId(userId);
    LockedTicketAggregate aggregate = lockTicket(ticketId);
    MaintenanceTicket ticket = aggregate.ticket();

    if (ticket.getAssigneeStaff() == null
        || !ticket.getAssigneeStaff().getId().equals(staff.getId())) {
      throw new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND);
    }
    validateStatusTransition(ticket.getStatus(), TicketStatus.IN_PROGRESS);

    ticket.setStatus(TicketStatus.IN_PROGRESS);
    MaintenanceTicket savedTicket = ticketRepository.save(ticket);

    notificationService.createNotification(
        ticket.getReporterTenant().getId(),
        NotificationEventType.TICKET_STATUS_UPDATED,
        "Kỹ thuật viên đang xử lý sự cố",
        "Sự cố " + ticket.getTicketCode() + " đã được kỹ thuật viên bắt đầu xử lý.",
        "TICKET_STATUS_" + savedTicket.getId() + "_IN_PROGRESS");

    log.info("Technician {} started ticket {}", staff.getFullName(), savedTicket.getTicketCode());
    return toDetailResponse(savedTicket, ViewerScope.TECHNICIAN);
  }

  @Override
  @Transactional
  public TicketDetailResponse completeTechnicianTicket(
      UUID userId, UUID ticketId, CompleteTechnicianTicketRequest request) {
    return completeTechnicianTicket(userId, ticketId, request, null);
  }

  @Override
  @Transactional
  public TicketDetailResponse completeTechnicianTicket(
      UUID userId,
      UUID ticketId,
      CompleteTechnicianTicketRequest request,
      MultipartFile resolutionImage) {
    StaffProfile staff = resolveTechnicianByUserId(userId);
    LockedTicketAggregate aggregate = lockTicket(ticketId);
    MaintenanceTicket ticket = aggregate.ticket();

    if (ticket.getAssigneeStaff() == null
        || !ticket.getAssigneeStaff().getId().equals(staff.getId())) {
      throw new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND);
    }
    if (ticket.getStatus() == TicketStatus.COMPLETED) {
      throw new BaseAppException(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);
    }

    ticket.setResolutionNotes(request.getResolutionNotes().trim());
    String previousResolutionKey = ticket.getResolutionImageFileKey();
    if (resolutionImage != null && !resolutionImage.isEmpty()) {
      String uploadedKey =
          uploadTicketImageToPrivateStorage(resolutionImage, RESOLUTION_IMAGE_KEY_PREFIX);
      ticket.setResolutionImageFileKey(uploadedKey);
      if (previousResolutionKey != null
          && !previousResolutionKey.isBlank()
          && !previousResolutionKey.equals(uploadedKey)) {
        schedulePostCommitDelete(previousResolutionKey);
      }
    } else if (request.getResolutionImageFileKey() != null
        && !request.getResolutionImageFileKey().isBlank()) {
      ticket.setResolutionImageFileKey(request.getResolutionImageFileKey().trim());
    }
    ticket.setStatus(TicketStatus.COMPLETED);
    ticket.setResolvedAt(Instant.now());

    MaintenanceTicket savedTicket = ticketRepository.save(ticket);

    if (request.getParts() != null && !request.getParts().isEmpty()) {
      for (CompleteTechnicianTicketRequest.ReplacementPartInput partInput : request.getParts()) {
        TicketReplacementPart part =
            TicketReplacementPart.builder()
                .ticket(savedTicket)
                .partName(partInput.getName().trim())
                .quantity(partInput.getQuantity())
                .unitCost(partInput.getUnitPrice())
                .build();
        replacementPartRepository.save(part);
      }
    }

    notificationService.createNotification(
        ticket.getReporterTenant().getId(),
        NotificationEventType.TICKET_RESOLVED,
        "Sự cố đã được giải quyết",
        "Sự cố "
            + ticket.getTicketCode()
            + " đã được giải quyết. Ghi chú: "
            + savedTicket.getResolutionNotes(),
        "TICKET_RESOLVED_" + savedTicket.getId());

    log.info("Technician {} completed ticket {}", staff.getFullName(), savedTicket.getTicketCode());
    return toDetailResponse(savedTicket, ViewerScope.TECHNICIAN);
  }

  @Override
  @Transactional
  public TicketDetailResponse uploadAdminReportImage(UUID ticketId, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BaseAppException(TicketErrorCode.IMAGE_FILE_REQUIRED);
    }
    MaintenanceTicket ticket = lockTicket(ticketId).ticket();
    String previousKey = ticket.getReportImageFileKey();
    String uploadedKey = uploadTicketImageToPrivateStorage(file, REPORT_IMAGE_KEY_PREFIX);
    ticket.setReportImageFileKey(uploadedKey);
    MaintenanceTicket saved = ticketRepository.save(ticket);
    if (previousKey != null && !previousKey.isBlank() && !previousKey.equals(uploadedKey)) {
      schedulePostCommitDelete(previousKey);
    }
    return toDetailResponse(saved, ViewerScope.ADMIN);
  }

  @Override
  @Transactional
  public TicketDetailResponse uploadAdminResolutionImage(UUID ticketId, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BaseAppException(TicketErrorCode.IMAGE_FILE_REQUIRED);
    }
    MaintenanceTicket ticket = lockTicket(ticketId).ticket();
    String previousKey = ticket.getResolutionImageFileKey();
    String uploadedKey = uploadTicketImageToPrivateStorage(file, RESOLUTION_IMAGE_KEY_PREFIX);
    ticket.setResolutionImageFileKey(uploadedKey);
    MaintenanceTicket saved = ticketRepository.save(ticket);
    if (previousKey != null && !previousKey.isBlank() && !previousKey.equals(uploadedKey)) {
      schedulePostCommitDelete(previousKey);
    }
    return toDetailResponse(saved, ViewerScope.ADMIN);
  }

  @Override
  @Transactional
  public TicketDetailResponse uploadTechnicianResolutionImage(
      UUID userId, UUID ticketId, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BaseAppException(TicketErrorCode.IMAGE_FILE_REQUIRED);
    }
    StaffProfile staff = resolveTechnicianByUserId(userId);
    MaintenanceTicket ticket = lockTicket(ticketId).ticket();
    if (ticket.getAssigneeStaff() == null
        || !ticket.getAssigneeStaff().getId().equals(staff.getId())) {
      throw new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND);
    }
    String previousKey = ticket.getResolutionImageFileKey();
    String uploadedKey = uploadTicketImageToPrivateStorage(file, RESOLUTION_IMAGE_KEY_PREFIX);
    ticket.setResolutionImageFileKey(uploadedKey);
    MaintenanceTicket saved = ticketRepository.save(ticket);
    if (previousKey != null && !previousKey.isBlank() && !previousKey.equals(uploadedKey)) {
      schedulePostCommitDelete(previousKey);
    }
    return toDetailResponse(saved, ViewerScope.TECHNICIAN);
  }

  @Override
  @Transactional(readOnly = true)
  public TicketImageContent loadReportImageForAdmin(UUID ticketId) {
    MaintenanceTicket ticket =
        ticketRepository
            .findById(ticketId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return loadStoredTicketImage(ticket, ticket.getReportImageFileKey(), "report");
  }

  @Override
  @Transactional(readOnly = true)
  public TicketImageContent loadResolutionImageForAdmin(UUID ticketId) {
    MaintenanceTicket ticket =
        ticketRepository
            .findById(ticketId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return loadStoredTicketImage(ticket, ticket.getResolutionImageFileKey(), "resolution");
  }

  @Override
  @Transactional(readOnly = true)
  public TicketImageContent loadReportImageForTechnician(UUID userId, UUID ticketId) {
    StaffProfile staff = resolveTechnicianByUserId(userId);
    MaintenanceTicket ticket =
        ticketRepository
            .findByIdAndAssigneeStaffId(ticketId, staff.getId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return loadStoredTicketImage(ticket, ticket.getReportImageFileKey(), "report");
  }

  @Override
  @Transactional(readOnly = true)
  public TicketImageContent loadResolutionImageForTechnician(UUID userId, UUID ticketId) {
    StaffProfile staff = resolveTechnicianByUserId(userId);
    MaintenanceTicket ticket =
        ticketRepository
            .findByIdAndAssigneeStaffId(ticketId, staff.getId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return loadStoredTicketImage(ticket, ticket.getResolutionImageFileKey(), "resolution");
  }

  @Override
  @Transactional(readOnly = true)
  public TicketImageContent loadReportImageForTenant(UUID userId, UUID ticketId) {
    Tenant tenant =
        tenantRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.REPORTER_NOT_FOUND));
    MaintenanceTicket ticket =
        ticketRepository
            .findByIdAndReporterTenantId(ticketId, tenant.getId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return loadStoredTicketImage(ticket, ticket.getReportImageFileKey(), "report");
  }

  @Override
  @Transactional(readOnly = true)
  public TicketImageContent loadResolutionImageForTenant(UUID userId, UUID ticketId) {
    Tenant tenant =
        tenantRepository
            .findByUserId(userId)
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.REPORTER_NOT_FOUND));
    MaintenanceTicket ticket =
        ticketRepository
            .findByIdAndReporterTenantId(ticketId, tenant.getId())
            .orElseThrow(() -> new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));
    return loadStoredTicketImage(ticket, ticket.getResolutionImageFileKey(), "resolution");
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
    return toDetailResponse(savedTicket, ViewerScope.ADMIN);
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
    return toDetailResponse(savedTicket, ViewerScope.ADMIN);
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
    return toDetailResponse(savedTicket, ViewerScope.ADMIN);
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
    return toDetailResponse(savedTicket, ViewerScope.ADMIN);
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
        .assigneeStaffId(
            ticket.getAssigneeStaff() != null ? ticket.getAssigneeStaff().getId() : null)
        .assigneeName(assigneeName)
        .deadlineAt(ticket.getDeadlineAt())
        .createdAt(ticket.getCreatedAt())
        .resolvedAt(ticket.getResolvedAt())
        .build();
  }

  private TicketDetailResponse toDetailResponse(MaintenanceTicket ticket, ViewerScope scope) {
    String assigneeName =
        ticket.getAssigneeStaff() != null ? ticket.getAssigneeStaff().getFullName() : null;
    String assigneePhone =
        ticket.getAssigneeStaff() != null ? ticket.getAssigneeStaff().getPhone() : null;
    String roomNumber = ticket.getRoom() != null ? ticket.getRoom().getRoomNumber() : null;
    Integer floor = ticket.getRoom() != null ? ticket.getRoom().getFloor() : null;
    String bedCode = ticket.getBed() != null ? ticket.getBed().getBedCode() : null;

    String reportImageUrl = null;
    if (ticket.getId() != null
        && ticket.getReportImageFileKey() != null
        && !ticket.getReportImageFileKey().isBlank()) {
      reportImageUrl =
          switch (scope) {
            case ADMIN -> adminReportImagePath(ticket.getId());
            case TECHNICIAN -> technicianReportImagePath(ticket.getId());
            case TENANT -> tenantReportImagePath(ticket.getId());
          };
    }

    String resolutionImageUrl = null;
    if (ticket.getId() != null
        && ticket.getResolutionImageFileKey() != null
        && !ticket.getResolutionImageFileKey().isBlank()) {
      resolutionImageUrl =
          switch (scope) {
            case ADMIN -> adminResolutionImagePath(ticket.getId());
            case TECHNICIAN -> technicianResolutionImagePath(ticket.getId());
            case TENANT -> tenantResolutionImagePath(ticket.getId());
          };
    }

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
        .reportImageUrl(reportImageUrl)
        .deadlineAt(ticket.getDeadlineAt())
        .resolutionNotes(ticket.getResolutionNotes())
        .resolutionImageFileKey(ticket.getResolutionImageFileKey())
        .resolutionImageUrl(resolutionImageUrl)
        .resolvedAt(ticket.getResolvedAt())
        .createdAt(ticket.getCreatedAt())
        .updatedAt(ticket.getCreatedAt()) // No updatedAt field in entity
        .build();
  }

  private TicketImageContent loadStoredTicketImage(
      MaintenanceTicket ticket, String imageKey, String suffix) {
    if (imageKey == null || imageKey.isBlank()) {
      throw new BaseAppException(TicketErrorCode.TICKET_IMAGE_NOT_FOUND);
    }

    StoredObjectContent stored;
    try {
      stored = privateObjectStorage.getObject(imageKey);
    } catch (ObjectStorageNotFoundException | IllegalArgumentException ex) {
      throw new BaseAppException(TicketErrorCode.TICKET_IMAGE_NOT_FOUND);
    }

    String contentType = resolveSafeImageContentType(stored.contentType(), imageKey);
    String extension = resolveSafeImageExtension(imageKey, contentType);
    String codePrefix =
        (ticket.getTicketCode() != null && !ticket.getTicketCode().isBlank())
            ? ticket.getTicketCode().trim()
            : "ticket";
    String downloadFilename = codePrefix + "-" + suffix + "." + extension;

    return new TicketImageContent(
        stored.resource(), contentType, stored.contentLength(), downloadFilename);
  }

  private static String resolveSafeImageContentType(String storedContentType, String imageKey) {
    if (storedContentType != null && !storedContentType.isBlank()) {
      int semicolonIndex = storedContentType.indexOf(';');
      String base =
          (semicolonIndex >= 0 ? storedContentType.substring(0, semicolonIndex) : storedContentType)
              .trim()
              .toLowerCase(Locale.ROOT);
      if ("image/jpeg".equals(base) || "image/pjpeg".equals(base)) {
        return MediaType.IMAGE_JPEG_VALUE;
      }
      if ("image/png".equals(base)) {
        return MediaType.IMAGE_PNG_VALUE;
      }
      if ("image/webp".equals(base)) {
        return "image/webp";
      }
    }
    String lowerKey = imageKey.toLowerCase(Locale.ROOT);
    if (lowerKey.endsWith(".png")) {
      return MediaType.IMAGE_PNG_VALUE;
    }
    if (lowerKey.endsWith(".webp")) {
      return "image/webp";
    }
    return MediaType.IMAGE_JPEG_VALUE;
  }

  private static String resolveSafeImageExtension(String imageKey, String contentType) {
    String lowerKey = imageKey.toLowerCase(Locale.ROOT);
    if (lowerKey.endsWith(".png")) {
      return "png";
    }
    if (lowerKey.endsWith(".webp")) {
      return "webp";
    }
    if (lowerKey.endsWith(".jpg") || lowerKey.endsWith(".jpeg")) {
      return "jpg";
    }
    if (MediaType.IMAGE_PNG_VALUE.equals(contentType)) {
      return "png";
    }
    if ("image/webp".equals(contentType)) {
      return "webp";
    }
    return "jpg";
  }

  private String uploadTicketImageToPrivateStorage(MultipartFile file, String keyPrefix) {
    if (file.getSize() > MAX_REPORT_IMAGE_FILE_SIZE) {
      throw new BaseAppException(TicketErrorCode.REPORT_IMAGE_SIZE_EXCEEDED);
    }

    String extension = extractNormalizedExtension(file.getOriginalFilename());
    String canonicalMime = EXTENSION_TO_MIME.get(extension);
    if (canonicalMime == null) {
      throw new BaseAppException(TicketErrorCode.UNSUPPORTED_REPORT_IMAGE_FORMAT);
    }

    String declaredMime = normalizeContentType(file.getContentType());
    if (declaredMime != null
        && !EXTENSION_TO_ALLOWED_DECLARED_MIMES.get(extension).contains(declaredMime)) {
      throw new BaseAppException(TicketErrorCode.UNSUPPORTED_REPORT_IMAGE_FORMAT);
    }

    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException ex) {
      log.error("Failed to read ticket image bytes", ex);
      throw new BaseAppException(SystemErrorCode.INTERNAL_SERVER_ERROR);
    }

    if (bytes.length == 0 || bytes.length > MAX_REPORT_IMAGE_FILE_SIZE) {
      throw new BaseAppException(TicketErrorCode.REPORT_IMAGE_SIZE_EXCEEDED);
    }
    if (!matchesMagicBytes(extension, bytes)) {
      throw new BaseAppException(TicketErrorCode.UNSUPPORTED_REPORT_IMAGE_FORMAT);
    }

    String key = keyPrefix + UUID.randomUUID() + "." + extension;
    privateObjectStorage.putObject(key, canonicalMime, bytes);
    registerRollbackObjectCleanup(key);
    return key;
  }

  private void schedulePostCommitDelete(String storageKey) {
    if (storageKey == null || storageKey.isBlank()) {
      return;
    }
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              deleteObjectBestEffort(storageKey);
            }
          });
    } else {
      deleteObjectBestEffort(storageKey);
    }
  }

  private void deleteObjectBestEffort(String storageKey) {
    try {
      privateObjectStorage.deleteObject(storageKey);
    } catch (RuntimeException ex) {
      log.warn("Failed to delete superseded ticket image key={}", storageKey, ex);
    }
  }

  private void registerRollbackObjectCleanup(String key) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED) {
              try {
                privateObjectStorage.deleteObject(key);
              } catch (RuntimeException ex) {
                log.warn("Failed to clean up rolled-back ticket image key={}", key, ex);
              }
            }
          }
        });
  }

  private static String extractNormalizedExtension(String filename) {
    if (filename == null || filename.isBlank()) {
      return "";
    }
    String cleanName = filename.trim();
    int lastDot = cleanName.lastIndexOf('.');
    if (lastDot < 0 || lastDot == cleanName.length() - 1) {
      return "";
    }
    return cleanName.substring(lastDot + 1).toLowerCase(Locale.ROOT);
  }

  private static String normalizeContentType(String contentType) {
    if (contentType == null || contentType.isBlank()) {
      return null;
    }
    int semicolon = contentType.indexOf(';');
    String base = semicolon >= 0 ? contentType.substring(0, semicolon) : contentType;
    String normalized = base.trim().toLowerCase(Locale.ROOT);
    return normalized.isEmpty() ? null : normalized;
  }

  private static boolean matchesMagicBytes(String extension, byte[] bytes) {
    return switch (extension) {
      case "jpg", "jpeg" ->
          bytes.length >= 3
              && (bytes[0] & 0xFF) == 0xFF
              && (bytes[1] & 0xFF) == 0xD8
              && (bytes[2] & 0xFF) == 0xFF;
      case "png" ->
          bytes.length >= 8
              && (bytes[0] & 0xFF) == 0x89
              && bytes[1] == 0x50
              && bytes[2] == 0x4E
              && bytes[3] == 0x47
              && bytes[4] == 0x0D
              && bytes[5] == 0x0A
              && bytes[6] == 0x1A
              && bytes[7] == 0x0A;
      case "webp" ->
          bytes.length >= 12
              && bytes[0] == 'R'
              && bytes[1] == 'I'
              && bytes[2] == 'F'
              && bytes[3] == 'F'
              && bytes[8] == 'W'
              && bytes[9] == 'E'
              && bytes[10] == 'B'
              && bytes[11] == 'P';
      default -> false;
    };
  }
}
