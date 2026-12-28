package com.uit.dormmanagement.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.BedStatus;
import com.uit.dormmanagement.enums.ContractStatus;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.NotificationEventType;
import com.uit.dormmanagement.enums.ResidentStatus;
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
import com.uit.dormmanagement.services.impl.TicketServiceImpl;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {

  private static final byte[] VALID_JPEG_BYTES =
      new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
  private static final byte[] VALID_PNG_BYTES =
      new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
  private static final byte[] VALID_WEBP_BYTES =
      new byte[] {
        'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
      };

  @Mock private MaintenanceTicketRepository ticketRepository;
  @Mock private RoomRepository roomRepository;
  @Mock private BedRepository bedRepository;
  @Mock private TenantRepository tenantRepository;
  @Mock private ContractRepository contractRepository;
  @Mock private StaffProfileRepository staffProfileRepository;
  @Mock private TicketReplacementPartRepository replacementPartRepository;
  @Mock private TicketCodeGenerator ticketCodeGenerator;
  @Mock private NotificationService notificationService;
  @Mock private PrivateObjectStorage privateObjectStorage;

  private TicketServiceImpl service;

  private UUID roomId;
  private UUID bedId;
  private UUID tenantUserId;
  private UUID tenantId;
  private UUID techUserId;
  private UUID techStaffId;
  private UUID ticketId;
  private Room room;
  private Bed bed;
  private Tenant tenant;
  private StaffProfile activeTech;
  private Contract activeContract;

  @BeforeEach
  void setUp() {
    service =
        new TicketServiceImpl(
            ticketRepository,
            roomRepository,
            bedRepository,
            tenantRepository,
            contractRepository,
            staffProfileRepository,
            replacementPartRepository,
            ticketCodeGenerator,
            notificationService,
            privateObjectStorage);

    roomId = UUID.randomUUID();
    bedId = UUID.randomUUID();
    tenantUserId = UUID.randomUUID();
    tenantId = UUID.randomUUID();
    techUserId = UUID.randomUUID();
    techStaffId = UUID.randomUUID();
    ticketId = UUID.randomUUID();

    room =
        Room.builder()
            .id(roomId)
            .roomNumber("P.302")
            .floor(3)
            .genderPolicy(GenderPolicy.MALE)
            .totalBeds((short) 4)
            .basePrice(new BigDecimal("1800000"))
            .build();

    bed =
        Bed.builder()
            .id(bedId)
            .room(room)
            .bedCode("G01")
            .slotKey("P.302-G01")
            .status(BedStatus.OCCUPIED)
            .build();

    User tenantUser =
        User.builder()
            .id(tenantUserId)
            .email("tenant@uit.edu.vn")
            .role(UserRole.TENANT)
            .status(UserStatus.ACTIVE)
            .build();

    tenant =
        Tenant.builder()
            .id(tenantId)
            .user(tenantUser)
            .tenantCode("KT001")
            .fullName("Nguyen Van A")
            .gender(GenderPolicy.MALE)
            .idCardNumber("079204001234")
            .phone("0901234567")
            .permanentAddress("TP.HCM")
            .residentStatus(ResidentStatus.ACTIVE)
            .build();

    User techUser =
        User.builder()
            .id(techUserId)
            .email("tech@uit.edu.vn")
            .role(UserRole.TECHNICIAN)
            .status(UserStatus.ACTIVE)
            .build();

    activeTech =
        StaffProfile.builder()
            .id(techStaffId)
            .user(techUser)
            .fullName("Tran Ky Thuat")
            .phone("0909888777")
            .build();

    activeContract =
        Contract.builder()
            .id(UUID.randomUUID())
            .contractCode("HD-2026-001")
            .tenant(tenant)
            .bed(bed)
            .status(ContractStatus.ACTIVE)
            .build();
  }

  @AfterEach
  void tearDownTxSync() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  private MaintenanceTicket sampleTicket(TicketStatus status, StaffProfile assignee) {
    Instant createdAt = Instant.parse("2026-12-20T08:00:00Z");
    return MaintenanceTicket.builder()
        .id(ticketId)
        .ticketCode("TK-261220-0001")
        .room(room)
        .bed(bed)
        .reporterTenant(tenant)
        .assigneeStaff(assignee)
        .title("Hỏng bóng đèn")
        .description("Bóng đèn đầu giường nhấp nháy")
        .category(TicketCategory.ELECTRIC)
        .priority(TicketPriority.HIGH)
        .status(status)
        .reportImageFileKey("tickets/init.png")
        .deadlineAt(Instant.parse("2026-12-22T10:00:00Z"))
        .createdAt(createdAt)
        .build();
  }

  @Test
  @DisplayName("getTickets: trims search query, passes null for blank search, and maps summary")
  void getTickets_trimsSearchAndMapsSummary() {
    Pageable pageable = PageRequest.of(0, 10);
    Instant from = Instant.parse("2026-12-01T00:00:00Z");
    Instant to = Instant.parse("2026-12-31T23:59:59Z");
    MaintenanceTicket assignedTicket = sampleTicket(TicketStatus.ASSIGNED, activeTech);
    MaintenanceTicket unassignedNoBed =
        MaintenanceTicket.builder()
            .id(UUID.randomUUID())
            .ticketCode("TK-261220-0002")
            .room(room)
            .bed(null)
            .reporterTenant(tenant)
            .assigneeStaff(null)
            .title("Mất mạng")
            .description("Wifi yếu")
            .category(TicketCategory.INTERNET)
            .priority(TicketPriority.NORMAL)
            .status(TicketStatus.UNASSIGNED)
            .createdAt(Instant.parse("2026-12-20T09:00:00Z"))
            .build();

    when(ticketRepository.findTicketsWithFilters(
            TicketStatus.ASSIGNED,
            TicketPriority.HIGH,
            TicketCategory.ELECTRIC,
            techStaffId,
            from,
            to,
            "P.302",
            pageable))
        .thenReturn(new PageImpl<>(List.of(assignedTicket, unassignedNoBed), pageable, 2));

    Page<TicketSummaryResponse> result =
        service.getTickets(
            pageable,
            TicketStatus.ASSIGNED,
            TicketPriority.HIGH,
            TicketCategory.ELECTRIC,
            techStaffId,
            from,
            to,
            "  P.302  ");

    assertThat(result.getContent()).hasSize(2);
    TicketSummaryResponse first = result.getContent().getFirst();
    assertThat(first.getTicketCode()).isEqualTo("TK-261220-0001");
    assertThat(first.getRoomNumber()).isEqualTo("P.302");
    assertThat(first.getBedCode()).isEqualTo("G01");
    assertThat(first.getAssigneeStaffId()).isEqualTo(techStaffId);
    assertThat(first.getAssigneeName()).isEqualTo("Tran Ky Thuat");
    assertThat(first.getReporterName()).isEqualTo("Nguyen Van A");

    TicketSummaryResponse second = result.getContent().get(1);
    assertThat(second.getBedCode()).isNull();
    assertThat(second.getAssigneeStaffId()).isNull();
    assertThat(second.getAssigneeName()).isNull();

    when(ticketRepository.findTicketsWithFilters(
            null, null, null, null, null, null, null, pageable))
        .thenReturn(Page.empty(pageable));
    Page<TicketSummaryResponse> blankSearchResult =
        service.getTickets(pageable, null, null, null, null, null, null, "   ");
    assertThat(blankSearchResult.getContent()).isEmpty();
    verify(ticketRepository)
        .findTicketsWithFilters(null, null, null, null, null, null, null, pageable);
  }

  @Test
  @DisplayName("getTicketById: returns mapped detail response and throws TICKET_NOT_FOUND")
  void getTicketById_returnsDetailAndThrowsWhenMissing() {
    MaintenanceTicket ticket = sampleTicket(TicketStatus.ASSIGNED, activeTech);
    when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(ticket));

    TicketDetailResponse detail = service.getTicketById(ticketId);

    assertThat(detail.getId()).isEqualTo(ticketId);
    assertThat(detail.getRoomId()).isEqualTo(roomId);
    assertThat(detail.getFloor()).isEqualTo(3);
    assertThat(detail.getBedId()).isEqualTo(bedId);
    assertThat(detail.getReporterTenantId()).isEqualTo(tenantId);
    assertThat(detail.getReporterIdCard()).isEqualTo("079204001234");
    assertThat(detail.getAssigneePhone()).isEqualTo("0909888777");
    assertThat(detail.getUpdatedAt()).isEqualTo(ticket.getCreatedAt());

    UUID missingId = UUID.randomUUID();
    when(ticketRepository.findById(missingId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getTicketById(missingId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "createTicket: creates ticket with bed and active technician, retries duplicate code, and notifies reporter")
  void createTicket_createsSuccessfullyWithRetryAndNotification() {
    Instant deadline = Instant.parse("2026-12-25T10:00:00Z");
    CreateTicketRequest request =
        CreateTicketRequest.builder()
            .roomId(roomId)
            .bedId(bedId)
            .reporterTenantId(tenantId)
            .assigneeStaffId(techStaffId)
            .title("Hỏng ổ cắm")
            .description("Ổ cắm lỏng")
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.URGENT)
            .deadlineAt(deadline)
            .reportImageFileKey("tickets/photo.jpg")
            .build();

    when(ticketCodeGenerator.generate()).thenReturn("TK-261226-0001", "TK-261226-0002");
    when(ticketRepository.existsByTicketCode("TK-261226-0001")).thenReturn(true);
    when(ticketRepository.existsByTicketCode("TK-261226-0002")).thenReturn(false);
    when(roomRepository.findById(roomId)).thenReturn(Optional.of(room));
    when(bedRepository.findById(bedId)).thenReturn(Optional.of(bed));
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
    when(staffProfileRepository.findByIdAndUser_Role(techStaffId, UserRole.TECHNICIAN))
        .thenReturn(Optional.of(activeTech));
    when(ticketRepository.save(any(MaintenanceTicket.class)))
        .thenAnswer(
            inv -> {
              MaintenanceTicket saved = inv.getArgument(0);
              saved.setId(ticketId);
              saved.setCreatedAt(Instant.parse("2026-12-26T02:00:00Z"));
              return saved;
            });

    TicketDetailResponse response = service.createTicket(request);

    assertThat(response.getId()).isEqualTo(ticketId);
    assertThat(response.getTicketCode()).isEqualTo("TK-261226-0002");
    assertThat(response.getStatus()).isEqualTo(TicketStatus.UNASSIGNED);
    assertThat(response.getAssigneeStaffId()).isEqualTo(techStaffId);
    assertThat(response.getDeadlineAt()).isEqualTo(deadline);
    verify(notificationService)
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.TICKET_CREATED),
            eq("Đã tạo sự cố mới"),
            eq("Sự cố TK-261226-0002: Hỏng ổ cắm đã được ghi nhận."),
            eq("TICKET_CREATED_" + ticketId));
  }

  @Test
  @DisplayName("createTicket: throws IllegalStateException when unique code fails after 10 retries")
  void createTicket_throwsWhenCodeGeneratorExhaustsRetries() {
    CreateTicketRequest request =
        CreateTicketRequest.builder()
            .roomId(roomId)
            .reporterTenantId(tenantId)
            .title("Test")
            .description("Desc")
            .category(TicketCategory.OTHER)
            .priority(TicketPriority.NORMAL)
            .build();

    when(ticketCodeGenerator.generate()).thenReturn("TK-DUP");
    when(ticketRepository.existsByTicketCode("TK-DUP")).thenReturn(true);

    assertThatThrownBy(() -> service.createTicket(request))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("10 attempts");
    verify(ticketRepository, never()).save(any());
  }

  @Test
  @DisplayName("createTicket: validates room, bed ownership, reporter, and active technician")
  void createTicket_validatesReferencesAndStatuses() {
    when(ticketCodeGenerator.generate()).thenReturn("TK-261226-0001");
    when(ticketRepository.existsByTicketCode("TK-261226-0001")).thenReturn(false);

    // 1. Room not found
    CreateTicketRequest missingRoomReq =
        CreateTicketRequest.builder()
            .roomId(roomId)
            .reporterTenantId(tenantId)
            .title("T")
            .description("D")
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.NORMAL)
            .build();
    when(roomRepository.findById(roomId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createTicket(missingRoomReq))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.ROOM_NOT_FOUND);

    // 2. Bed not found
    when(roomRepository.findById(roomId)).thenReturn(Optional.of(room));
    CreateTicketRequest missingBedReq =
        CreateTicketRequest.builder()
            .roomId(roomId)
            .bedId(bedId)
            .reporterTenantId(tenantId)
            .title("T")
            .description("D")
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.NORMAL)
            .build();
    when(bedRepository.findById(bedId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createTicket(missingBedReq))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.BED_NOT_FOUND);

    // 3. Bed belongs to another room
    Room otherRoom = Room.builder().id(UUID.randomUUID()).roomNumber("P.999").build();
    Bed otherRoomBed = Bed.builder().id(bedId).room(otherRoom).bedCode("G02").build();
    when(bedRepository.findById(bedId)).thenReturn(Optional.of(otherRoomBed));
    assertThatThrownBy(() -> service.createTicket(missingBedReq))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.BED_NOT_FOUND);

    // 4. Reporter not found
    when(bedRepository.findById(bedId)).thenReturn(Optional.of(bed));
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createTicket(missingBedReq))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.REPORTER_NOT_FOUND);

    // 5. Assignee not found
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
    CreateTicketRequest withAssigneeReq =
        CreateTicketRequest.builder()
            .roomId(roomId)
            .bedId(bedId)
            .reporterTenantId(tenantId)
            .assigneeStaffId(techStaffId)
            .title("T")
            .description("D")
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.NORMAL)
            .build();
    when(staffProfileRepository.findByIdAndUser_Role(techStaffId, UserRole.TECHNICIAN))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createTicket(withAssigneeReq))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_ASSIGNEE);

    // 6. Assignee locked
    StaffProfile lockedTech =
        StaffProfile.builder()
            .id(techStaffId)
            .user(
                User.builder()
                    .id(techUserId)
                    .role(UserRole.TECHNICIAN)
                    .status(UserStatus.LOCKED)
                    .build())
            .fullName("Locked Tech")
            .build();
    when(staffProfileRepository.findByIdAndUser_Role(techStaffId, UserRole.TECHNICIAN))
        .thenReturn(Optional.of(lockedTech));
    assertThatThrownBy(() -> service.createTicket(withAssigneeReq))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_ASSIGNEE);
  }

  @Test
  @DisplayName("createTenantTicket: enforces tenant existence, active contract, and room/bed match")
  void createTenantTicket_enforcesTenantAndRoomAccess() {
    CreateTenantTicketRequest request =
        CreateTenantTicketRequest.builder()
            .roomId(roomId)
            .bedId(bedId)
            .title("Rò nước")
            .description("Vòi sen rỉ nước")
            .category(TicketCategory.WATER)
            .priority(TicketPriority.HIGH)
            .build();

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, null))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.REPORTER_NOT_FOUND);

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(tenant));
    when(contractRepository.findByTenantIdAndStatus(tenantId, ContractStatus.ACTIVE))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, null))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TENANT_ROOM_ACCESS_DENIED);

    when(contractRepository.findByTenantIdAndStatus(tenantId, ContractStatus.ACTIVE))
        .thenReturn(Optional.of(activeContract));

    CreateTenantTicketRequest wrongRoomReq =
        CreateTenantTicketRequest.builder()
            .roomId(UUID.randomUUID())
            .title("T")
            .description("D")
            .category(TicketCategory.WATER)
            .priority(TicketPriority.NORMAL)
            .build();
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, wrongRoomReq, null))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TENANT_ROOM_ACCESS_DENIED);

    CreateTenantTicketRequest wrongBedReq =
        CreateTenantTicketRequest.builder()
            .roomId(roomId)
            .bedId(UUID.randomUUID())
            .title("T")
            .description("D")
            .category(TicketCategory.WATER)
            .priority(TicketPriority.NORMAL)
            .build();
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, wrongBedReq, null))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TENANT_ROOM_ACCESS_DENIED);
  }

  @Test
  @DisplayName(
      "createTenantTicket: uploads valid JPEG, PNG (with charset), and WEBP images and cleans up on rollback")
  void createTenantTicket_uploadsValidImagesAndHandlesRollbackCleanup() {
    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(tenant));
    when(contractRepository.findByTenantIdAndStatus(tenantId, ContractStatus.ACTIVE))
        .thenReturn(Optional.of(activeContract));
    when(ticketCodeGenerator.generate()).thenReturn("TK-261226-0010");
    when(ticketRepository.existsByTicketCode(anyString())).thenReturn(false);
    when(roomRepository.findById(roomId)).thenReturn(Optional.of(room));
    when(bedRepository.findById(bedId)).thenReturn(Optional.of(bed));
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
    when(ticketRepository.save(any(MaintenanceTicket.class)))
        .thenAnswer(
            inv -> {
              MaintenanceTicket saved = inv.getArgument(0);
              saved.setId(ticketId);
              return saved;
            });

    CreateTenantTicketRequest request =
        CreateTenantTicketRequest.builder()
            .roomId(roomId)
            .bedId(null)
            .title("Hỏng quạt")
            .description("Quạt không quay")
            .category(TicketCategory.AMENITY)
            .priority(TicketPriority.NORMAL)
            .reportImageFileKey("tickets/fallback.png")
            .build();

    // No file or empty MockMultipartFile -> keeps request key and skips storage upload
    TicketDetailResponse noFileRes = service.createTenantTicket(tenantUserId, request, null);
    assertThat(noFileRes.getReportImageFileKey()).isEqualTo("tickets/fallback.png");
    MockMultipartFile emptyFile =
        new MockMultipartFile("reportImage", "empty.png", "image/png", new byte[0]);
    TicketDetailResponse emptyFileRes =
        service.createTenantTicket(tenantUserId, request, emptyFile);
    assertThat(emptyFileRes.getReportImageFileKey()).isEqualTo("tickets/fallback.png");
    verifyNoInteractions(privateObjectStorage);

    // JPEG file
    MockMultipartFile jpegFile =
        new MockMultipartFile("reportImage", "photo.JPG", "image/jpeg", VALID_JPEG_BYTES);
    TicketDetailResponse jpegRes = service.createTenantTicket(tenantUserId, request, jpegFile);
    assertThat(jpegRes.getReportImageFileKey()).startsWith("tickets/").endsWith(".jpg");
    verify(privateObjectStorage)
        .putObject(jpegRes.getReportImageFileKey(), "image/jpeg", VALID_JPEG_BYTES);

    // WEBP file
    MockMultipartFile webpFile =
        new MockMultipartFile("reportImage", "photo.webp", "image/webp", VALID_WEBP_BYTES);
    TicketDetailResponse webpRes = service.createTenantTicket(tenantUserId, request, webpFile);
    assertThat(webpRes.getReportImageFileKey()).startsWith("tickets/").endsWith(".webp");
    verify(privateObjectStorage)
        .putObject(webpRes.getReportImageFileKey(), "image/webp", VALID_WEBP_BYTES);

    // PNG with charset + active TransactionSynchronization rollback cleanup
    TransactionSynchronizationManager.initSynchronization();
    MockMultipartFile pngFile =
        new MockMultipartFile(
            "reportImage", "evidence.png", "image/png; charset=binary", VALID_PNG_BYTES);
    TicketDetailResponse pngRes = service.createTenantTicket(tenantUserId, request, pngFile);
    String uploadedKey = pngRes.getReportImageFileKey();
    assertThat(uploadedKey).startsWith("tickets/").endsWith(".png");
    verify(privateObjectStorage).putObject(uploadedKey, "image/png", VALID_PNG_BYTES);

    List<TransactionSynchronization> syncs =
        TransactionSynchronizationManager.getSynchronizations();
    assertThat(syncs).hasSize(1);
    syncs.getFirst().afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
    verify(privateObjectStorage, never()).deleteObject(uploadedKey);

    syncs.getFirst().afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
    verify(privateObjectStorage).deleteObject(uploadedKey);
  }

  @Test
  @DisplayName(
      "createTenantTicket: rejects oversized, invalid extension, mismatched MIME, spoofed magic bytes, and IO error")
  void createTenantTicket_validatesReportImageErrors() throws Exception {
    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(tenant));
    when(contractRepository.findByTenantIdAndStatus(tenantId, ContractStatus.ACTIVE))
        .thenReturn(Optional.of(activeContract));

    CreateTenantTicketRequest request =
        CreateTenantTicketRequest.builder()
            .roomId(roomId)
            .title("T")
            .description("D")
            .category(TicketCategory.FURNITURE)
            .priority(TicketPriority.NORMAL)
            .build();

    // > 5MB
    MultipartFile oversized = mock(MultipartFile.class);
    when(oversized.isEmpty()).thenReturn(false);
    when(oversized.getSize()).thenReturn(5L * 1024 * 1024 + 1);
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, oversized))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.REPORT_IMAGE_SIZE_EXCEEDED);

    // Zero-byte payload (non-empty metadata, but getBytes() returns empty array)
    MultipartFile zeroBytePayload = mock(MultipartFile.class);
    when(zeroBytePayload.isEmpty()).thenReturn(false);
    when(zeroBytePayload.getSize()).thenReturn(1L);
    when(zeroBytePayload.getOriginalFilename()).thenReturn("zero.png");
    when(zeroBytePayload.getContentType()).thenReturn("image/png");
    when(zeroBytePayload.getBytes()).thenReturn(new byte[0]);
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, zeroBytePayload))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.REPORT_IMAGE_SIZE_EXCEEDED);

    // Unsupported extension
    MockMultipartFile pdfFile =
        new MockMultipartFile("reportImage", "doc.pdf", "application/pdf", "%PDF-1.7".getBytes());
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, pdfFile))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.UNSUPPORTED_REPORT_IMAGE_FORMAT);

    // Mismatched declared MIME
    MockMultipartFile mismatchMime =
        new MockMultipartFile("reportImage", "photo.png", "image/jpeg", VALID_PNG_BYTES);
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, mismatchMime))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.UNSUPPORTED_REPORT_IMAGE_FORMAT);

    // Spoofed magic bytes (.png filename + image/png MIME, but JPEG bytes)
    MockMultipartFile spoofedBytes =
        new MockMultipartFile("reportImage", "fake.png", "image/png", VALID_JPEG_BYTES);
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, spoofedBytes))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.UNSUPPORTED_REPORT_IMAGE_FORMAT);

    // IOException reading bytes
    MultipartFile brokenFile = mock(MultipartFile.class);
    when(brokenFile.isEmpty()).thenReturn(false);
    when(brokenFile.getSize()).thenReturn(16L);
    when(brokenFile.getOriginalFilename()).thenReturn("ok.png");
    when(brokenFile.getContentType()).thenReturn("image/png");
    when(brokenFile.getBytes()).thenThrow(new IOException("disk read error"));
    assertThatThrownBy(() -> service.createTenantTicket(tenantUserId, request, brokenFile))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(SystemErrorCode.INTERNAL_SERVER_ERROR);

    // Rollback cleanup swallows deleteObject RuntimeException without throwing
    TransactionSynchronizationManager.initSynchronization();
    when(ticketCodeGenerator.generate()).thenReturn("TK-261226-0099");
    when(ticketRepository.existsByTicketCode("TK-261226-0099")).thenReturn(false);
    when(roomRepository.findById(roomId)).thenReturn(Optional.of(room));
    when(bedRepository.findById(bedId)).thenReturn(Optional.of(bed));
    when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
    when(ticketRepository.save(any(MaintenanceTicket.class)))
        .thenAnswer(
            inv -> {
              MaintenanceTicket saved = inv.getArgument(0);
              saved.setId(ticketId);
              return saved;
            });
    doThrow(new RuntimeException("S3 cleanup failure"))
        .when(privateObjectStorage)
        .deleteObject(anyString());
    MockMultipartFile validPng =
        new MockMultipartFile("reportImage", "ok.png", "image/png", VALID_PNG_BYTES);
    service.createTenantTicket(tenantUserId, request, validPng);
    TransactionSynchronizationManager.getSynchronizations()
        .getFirst()
        .afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
    verify(privateObjectStorage).deleteObject(anyString());
  }

  @Test
  @DisplayName("getTenantTickets & getTenantTicketById: return tenant's tickets and handle errors")
  void getTenantTicketsAndDetail_returnsExpectedResults() {
    Pageable pageable = PageRequest.of(0, 5);
    MaintenanceTicket ticket = sampleTicket(TicketStatus.UNASSIGNED, null);

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(tenant));
    when(ticketRepository.findByReporterTenantId(tenantId, pageable))
        .thenReturn(new PageImpl<>(List.of(ticket), pageable, 1));
    when(ticketRepository.findByIdAndReporterTenantId(ticketId, tenantId))
        .thenReturn(Optional.of(ticket));

    Page<TicketSummaryResponse> page = service.getTenantTickets(tenantUserId, pageable);
    assertThat(page.getTotalElements()).isEqualTo(1);
    assertThat(page.getContent().getFirst().getTicketCode()).isEqualTo("TK-261220-0001");

    TicketDetailResponse detail = service.getTenantTicketById(tenantUserId, ticketId);
    assertThat(detail.getId()).isEqualTo(ticketId);

    UUID otherTicketId = UUID.randomUUID();
    when(ticketRepository.findByIdAndReporterTenantId(otherTicketId, tenantId))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getTenantTicketById(tenantUserId, otherTicketId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_NOT_FOUND);

    UUID unknownUser = UUID.randomUUID();
    when(tenantRepository.findByUserId(unknownUser)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getTenantTickets(unknownUser, pageable))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.REPORTER_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "getTechnicianTickets & getTechnicianTicketById: filter by status, validate technician role/status")
  void getTechnicianTicketsAndDetail_validatesTechnicianAndFilters() {
    Pageable pageable = PageRequest.of(0, 10);
    MaintenanceTicket ticket = sampleTicket(TicketStatus.ASSIGNED, activeTech);

    when(staffProfileRepository.findByUserId(techUserId)).thenReturn(Optional.of(activeTech));
    when(ticketRepository.findByAssigneeStaffId(techStaffId, pageable))
        .thenReturn(new PageImpl<>(List.of(ticket), pageable, 1));
    when(ticketRepository.findByAssigneeStaffIdAndStatus(
            techStaffId, TicketStatus.ASSIGNED, pageable))
        .thenReturn(new PageImpl<>(List.of(ticket), pageable, 1));
    when(ticketRepository.findByIdAndAssigneeStaffId(ticketId, techStaffId))
        .thenReturn(Optional.of(ticket));

    assertThat(service.getTechnicianTickets(techUserId, null, pageable).getContent()).hasSize(1);
    assertThat(
            service.getTechnicianTickets(techUserId, TicketStatus.ASSIGNED, pageable).getContent())
        .hasSize(1);
    assertThat(service.getTechnicianTicketById(techUserId, ticketId).getId()).isEqualTo(ticketId);

    // Missing ticket for this technician
    UUID missingId = UUID.randomUUID();
    when(ticketRepository.findByIdAndAssigneeStaffId(missingId, techStaffId))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getTechnicianTicketById(techUserId, missingId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_NOT_FOUND);

    // Manager role cannot act as technician
    StaffProfile managerStaff =
        StaffProfile.builder()
            .id(UUID.randomUUID())
            .user(
                User.builder()
                    .id(UUID.randomUUID())
                    .role(UserRole.MANAGER)
                    .status(UserStatus.ACTIVE)
                    .build())
            .build();
    when(staffProfileRepository.findByUserId(managerStaff.getUser().getId()))
        .thenReturn(Optional.of(managerStaff));
    assertThatThrownBy(
            () -> service.getTechnicianTickets(managerStaff.getUser().getId(), null, pageable))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_ASSIGNEE);

    // Locked technician rejected
    StaffProfile lockedTech =
        StaffProfile.builder()
            .id(UUID.randomUUID())
            .user(
                User.builder()
                    .id(UUID.randomUUID())
                    .role(UserRole.TECHNICIAN)
                    .status(UserStatus.LOCKED)
                    .build())
            .build();
    when(staffProfileRepository.findByUserId(lockedTech.getUser().getId()))
        .thenReturn(Optional.of(lockedTech));
    assertThatThrownBy(
            () -> service.getTechnicianTickets(lockedTech.getUser().getId(), null, pageable))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_ASSIGNEE);
  }

  @Test
  @DisplayName(
      "startTechnicianTicket: transitions assigned ticket to IN_PROGRESS and rejects wrong assignee or completed")
  void startTechnicianTicket_transitionsAndValidatesOwnership() {
    when(staffProfileRepository.findByUserId(techUserId)).thenReturn(Optional.of(activeTech));

    MaintenanceTicket assignedTicket = sampleTicket(TicketStatus.ASSIGNED, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(assignedTicket));
    when(ticketRepository.save(assignedTicket)).thenReturn(assignedTicket);

    TicketDetailResponse res = service.startTechnicianTicket(techUserId, ticketId);

    assertThat(res.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
    verify(notificationService)
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.TICKET_STATUS_UPDATED),
            eq("Kỹ thuật viên đang xử lý sự cố"),
            anyString(),
            eq("TICKET_STATUS_" + ticketId + "_IN_PROGRESS"));

    // Wrong assignee
    StaffProfile otherTech = StaffProfile.builder().id(UUID.randomUUID()).build();
    MaintenanceTicket otherTicket = sampleTicket(TicketStatus.ASSIGNED, otherTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(otherTicket));
    assertThatThrownBy(() -> service.startTechnicianTicket(techUserId, ticketId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_NOT_FOUND);

    // Already completed
    MaintenanceTicket completedTicket = sampleTicket(TicketStatus.COMPLETED, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(completedTicket));
    assertThatThrownBy(() -> service.startTechnicianTicket(techUserId, ticketId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);
  }

  @Test
  @DisplayName(
      "completeTechnicianTicket: completes ticket, saves replacement parts when provided, and notifies reporter")
  void completeTechnicianTicket_completesWithAndWithoutParts() {
    when(staffProfileRepository.findByUserId(techUserId)).thenReturn(Optional.of(activeTech));

    MaintenanceTicket inProgressTicket = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(inProgressTicket));
    when(ticketRepository.save(inProgressTicket)).thenReturn(inProgressTicket);

    CompleteTechnicianTicketRequest reqWithParts =
        CompleteTechnicianTicketRequest.builder()
            .resolutionNotes("  Đã thay bóng LED mới  ")
            .resolutionImageFileKey("  tickets/resolved.png  ")
            .parts(
                List.of(
                    CompleteTechnicianTicketRequest.ReplacementPartInput.builder()
                        .name("  Bóng LED 12W  ")
                        .quantity(2)
                        .unitPrice(new BigDecimal("45000"))
                        .build()))
            .build();

    TicketDetailResponse res = service.completeTechnicianTicket(techUserId, ticketId, reqWithParts);

    assertThat(res.getStatus()).isEqualTo(TicketStatus.COMPLETED);
    assertThat(res.getResolutionNotes()).isEqualTo("Đã thay bóng LED mới");
    assertThat(res.getResolutionImageFileKey()).isEqualTo("tickets/resolved.png");
    assertThat(res.getResolvedAt()).isNotNull();

    ArgumentCaptor<TicketReplacementPart> partCaptor =
        ArgumentCaptor.forClass(TicketReplacementPart.class);
    verify(replacementPartRepository).save(partCaptor.capture());
    assertThat(partCaptor.getValue().getPartName()).isEqualTo("Bóng LED 12W");
    assertThat(partCaptor.getValue().getQuantity()).isEqualTo(2);
    assertThat(partCaptor.getValue().getUnitCost()).isEqualByComparingTo("45000");
    verify(notificationService)
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.TICKET_RESOLVED),
            eq("Sự cố đã được giải quyết"),
            eq("Sự cố TK-261220-0001 đã được giải quyết. Ghi chú: Đã thay bóng LED mới"),
            eq("TICKET_RESOLVED_" + ticketId));

    // Completing without parts does not save any part
    MaintenanceTicket secondTicket = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(secondTicket));
    when(ticketRepository.save(secondTicket)).thenReturn(secondTicket);
    CompleteTechnicianTicketRequest reqNoParts =
        CompleteTechnicianTicketRequest.builder()
            .resolutionNotes("Đã siết lại ốc")
            .resolutionImageFileKey("   ")
            .parts(List.of())
            .build();

    TicketDetailResponse noPartRes =
        service.completeTechnicianTicket(techUserId, ticketId, reqNoParts);
    assertThat(noPartRes.getStatus()).isEqualTo(TicketStatus.COMPLETED);
    assertThat(noPartRes.getResolutionImageFileKey()).isNull();
    verify(replacementPartRepository, times(1)).save(any());

    // Rejects already completed or unassigned
    assertThatThrownBy(() -> service.completeTechnicianTicket(techUserId, ticketId, reqNoParts))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);

    MaintenanceTicket unassigned = sampleTicket(TicketStatus.UNASSIGNED, null);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(unassigned));
    assertThatThrownBy(() -> service.completeTechnicianTicket(techUserId, ticketId, reqNoParts))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "assignTicket: assigns from UNASSIGNED/ASSIGNED, rejects IN_PROGRESS/COMPLETED and invalid staff")
  void assignTicket_validatesStatusAndAssignee() {
    AssignTicketRequest request =
        AssignTicketRequest.builder().assigneeStaffId(techStaffId).build();
    MaintenanceTicket unassigned = sampleTicket(TicketStatus.UNASSIGNED, null);

    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(unassigned));
    when(staffProfileRepository.findByIdAndUser_Role(techStaffId, UserRole.TECHNICIAN))
        .thenReturn(Optional.of(activeTech));
    when(ticketRepository.save(unassigned)).thenReturn(unassigned);

    TicketDetailResponse assigned = service.assignTicket(ticketId, request);
    assertThat(assigned.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
    assertThat(assigned.getAssigneeStaffId()).isEqualTo(techStaffId);
    verify(notificationService)
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.TICKET_STATUS_UPDATED),
            eq("Sự cố đã được phân công"),
            anyString(),
            eq("TICKET_ASSIGNED_NOTIFY_" + ticketId));

    // Rejects IN_PROGRESS
    MaintenanceTicket inProgress = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(inProgress));
    assertThatThrownBy(() -> service.assignTicket(ticketId, request))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);

    // Rejects locked assignee
    MaintenanceTicket assignedAgain = sampleTicket(TicketStatus.ASSIGNED, activeTech);
    StaffProfile lockedTech =
        StaffProfile.builder()
            .id(techStaffId)
            .user(
                User.builder()
                    .id(techUserId)
                    .role(UserRole.TECHNICIAN)
                    .status(UserStatus.LOCKED)
                    .build())
            .build();
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(assignedAgain));
    when(staffProfileRepository.findByIdAndUser_Role(techStaffId, UserRole.TECHNICIAN))
        .thenReturn(Optional.of(lockedTech));
    assertThatThrownBy(() -> service.assignTicket(ticketId, request))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_ASSIGNEE);
  }

  @Test
  @DisplayName(
      "updateTicket: promotes UNASSIGNED to ASSIGNED when assignee set, updates deadline, and validates assignee")
  void updateTicket_updatesAssigneeAndDeadline() {
    Instant newDeadline = Instant.parse("2026-12-28T17:00:00Z");
    MaintenanceTicket unassigned = sampleTicket(TicketStatus.UNASSIGNED, null);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(unassigned));
    when(staffProfileRepository.findByIdAndUser_Role(techStaffId, UserRole.TECHNICIAN))
        .thenReturn(Optional.of(activeTech));
    when(ticketRepository.save(unassigned)).thenReturn(unassigned);

    UpdateTicketRequest req =
        UpdateTicketRequest.builder().assigneeStaffId(techStaffId).deadlineAt(newDeadline).build();
    TicketDetailResponse res = service.updateTicket(ticketId, req);

    assertThat(res.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
    assertThat(res.getAssigneeStaffId()).isEqualTo(techStaffId);
    assertThat(res.getDeadlineAt()).isEqualTo(newDeadline);

    // Already IN_PROGRESS keeps status when reassigning
    MaintenanceTicket inProgress = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(inProgress));
    when(ticketRepository.save(inProgress)).thenReturn(inProgress);
    TicketDetailResponse keptRes = service.updateTicket(ticketId, req);
    assertThat(keptRes.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
  }

  @Test
  @DisplayName(
      "updateTicketStatus: updates status, sets resolvedAt on COMPLETED, and blocks COMPLETED")
  void updateTicketStatus_updatesAndGuardsCompleted() {
    MaintenanceTicket ticket = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(ticket));
    when(ticketRepository.save(ticket)).thenReturn(ticket);

    TicketDetailResponse completed = service.updateTicketStatus(ticketId, TicketStatus.COMPLETED);
    assertThat(completed.getStatus()).isEqualTo(TicketStatus.COMPLETED);
    assertThat(completed.getResolvedAt()).isNotNull();
    verify(notificationService)
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.TICKET_STATUS_UPDATED),
            eq("Cập nhật trạng thái sự cố"),
            anyString(),
            eq("TICKET_STATUS_" + ticketId + "_COMPLETED"));

    assertThatThrownBy(() -> service.updateTicketStatus(ticketId, TicketStatus.ASSIGNED))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);
  }

  @Test
  @DisplayName(
      "addResolution: completes ticket when notes non-blank, keeps status when notes blank, and blocks COMPLETED")
  void addResolution_updatesFieldsAndCompletesWhenNotesPresent() {
    MaintenanceTicket ticket = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(ticket));
    when(ticketRepository.save(ticket)).thenReturn(ticket);

    // Blank notes -> does not mark COMPLETED
    UpdateTicketRequest imageOnlyReq =
        UpdateTicketRequest.builder()
            .resolutionNotes("   ")
            .resolutionImageFileKey("tickets/progress.png")
            .build();
    TicketDetailResponse partialRes = service.addResolution(ticketId, imageOnlyReq);
    assertThat(partialRes.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
    assertThat(partialRes.getResolvedAt()).isNull();
    assertThat(partialRes.getResolutionImageFileKey()).isEqualTo("tickets/progress.png");

    // Non-blank notes -> marks COMPLETED + resolvedAt
    Instant newDeadline = Instant.parse("2026-12-29T10:00:00Z");
    UpdateTicketRequest finalReq =
        UpdateTicketRequest.builder()
            .resolutionNotes("Đã xử lý xong hoàn toàn")
            .resolutionImageFileKey("tickets/done.png")
            .deadlineAt(newDeadline)
            .build();
    TicketDetailResponse doneRes = service.addResolution(ticketId, finalReq);
    assertThat(doneRes.getStatus()).isEqualTo(TicketStatus.COMPLETED);
    assertThat(doneRes.getResolvedAt()).isNotNull();
    assertThat(doneRes.getDeadlineAt()).isEqualTo(newDeadline);
    verify(notificationService, times(2))
        .createNotification(
            eq(tenantId),
            eq(NotificationEventType.TICKET_RESOLVED),
            eq("Sự cố đã được giải quyết"),
            anyString(),
            eq("TICKET_RESOLVED_" + ticketId));

    // Rejects when already COMPLETED
    assertThatThrownBy(() -> service.addResolution(ticketId, finalReq))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION);
  }

  @Test
  @DisplayName("toDetailResponse: populates role-scoped image URLs only when keys are present")
  void getTicketDetails_populatesRoleScopedImageUrls() {
    MaintenanceTicket withBoth = sampleTicket(TicketStatus.COMPLETED, activeTech);
    withBoth.setReportImageFileKey("tickets/report.jpg");
    withBoth.setResolutionImageFileKey("tickets/resolutions/done.png");

    when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(withBoth));
    TicketDetailResponse adminRes = service.getTicketById(ticketId);
    assertThat(adminRes.getReportImageUrl())
        .isEqualTo("/api/v1/admin/tickets/" + ticketId + "/report-image");
    assertThat(adminRes.getResolutionImageUrl())
        .isEqualTo("/api/v1/admin/tickets/" + ticketId + "/resolution-image");

    when(staffProfileRepository.findByUserId(techUserId)).thenReturn(Optional.of(activeTech));
    when(ticketRepository.findByIdAndAssigneeStaffId(ticketId, techStaffId))
        .thenReturn(Optional.of(withBoth));
    TicketDetailResponse techRes = service.getTechnicianTicketById(techUserId, ticketId);
    assertThat(techRes.getReportImageUrl())
        .isEqualTo("/api/v1/technician/tickets/" + ticketId + "/report-image");
    assertThat(techRes.getResolutionImageUrl())
        .isEqualTo("/api/v1/technician/tickets/" + ticketId + "/resolution-image");

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(tenant));
    when(ticketRepository.findByIdAndReporterTenantId(ticketId, tenantId))
        .thenReturn(Optional.of(withBoth));
    TicketDetailResponse tenantRes = service.getTenantTicketById(tenantUserId, ticketId);
    assertThat(tenantRes.getReportImageUrl())
        .isEqualTo("/api/v1/tenant/tickets/" + ticketId + "/report-image");
    assertThat(tenantRes.getResolutionImageUrl())
        .isEqualTo("/api/v1/tenant/tickets/" + ticketId + "/resolution-image");

    MaintenanceTicket withoutImages = sampleTicket(TicketStatus.UNASSIGNED, null);
    withoutImages.setReportImageFileKey(null);
    withoutImages.setResolutionImageFileKey(null);
    when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(withoutImages));
    TicketDetailResponse noImgRes = service.getTicketById(ticketId);
    assertThat(noImgRes.getReportImageUrl()).isNull();
    assertThat(noImgRes.getResolutionImageUrl()).isNull();
  }

  @Test
  @DisplayName(
      "loadReportImage/loadResolutionImage: streams stored object and maps missing/invalid keys to TICKET_404_IMAGE")
  void loadTicketImages_streamsAndHandlesErrors() {
    MaintenanceTicket ticket = sampleTicket(TicketStatus.COMPLETED, activeTech);
    ticket.setReportImageFileKey("tickets/scene.png");
    ticket.setResolutionImageFileKey("/uploads/legacy-invalid.jpg");

    when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(ticket));
    when(privateObjectStorage.getObject("tickets/scene.png"))
        .thenReturn(
            new StoredObjectContent(
                new ByteArrayResource(VALID_PNG_BYTES), "image/png", VALID_PNG_BYTES.length));

    TicketImageContent adminReport = service.loadReportImageForAdmin(ticketId);
    assertThat(adminReport.contentType()).isEqualTo("image/png");
    assertThat(adminReport.contentLength()).isEqualTo(VALID_PNG_BYTES.length);
    assertThat(adminReport.downloadFilename()).isEqualTo("TK-261220-0001-report.png");

    // Legacy /uploads/... key triggers IllegalArgumentException in validateKey -> mapped to 404
    when(privateObjectStorage.getObject("/uploads/legacy-invalid.jpg"))
        .thenThrow(new IllegalArgumentException("Invalid object storage key"));
    assertThatThrownBy(() -> service.loadResolutionImageForAdmin(ticketId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_IMAGE_NOT_FOUND);

    // Missing object in storage -> mapped to 404
    ticket.setResolutionImageFileKey("tickets/resolutions/missing.jpg");
    when(privateObjectStorage.getObject("tickets/resolutions/missing.jpg"))
        .thenThrow(new ObjectStorageNotFoundException("not found"));
    assertThatThrownBy(() -> service.loadResolutionImageForAdmin(ticketId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_IMAGE_NOT_FOUND);

    // Technician and tenant scoping
    when(staffProfileRepository.findByUserId(techUserId)).thenReturn(Optional.of(activeTech));
    when(ticketRepository.findByIdAndAssigneeStaffId(ticketId, techStaffId))
        .thenReturn(Optional.of(ticket));
    assertThat(service.loadReportImageForTechnician(techUserId, ticketId).downloadFilename())
        .isEqualTo("TK-261220-0001-report.png");

    when(tenantRepository.findByUserId(tenantUserId)).thenReturn(Optional.of(tenant));
    when(ticketRepository.findByIdAndReporterTenantId(ticketId, tenantId))
        .thenReturn(Optional.of(ticket));
    assertThat(service.loadReportImageForTenant(tenantUserId, ticketId).downloadFilename())
        .isEqualTo("TK-261220-0001-report.png");

    // Blank key -> TICKET_IMAGE_NOT_FOUND
    ticket.setReportImageFileKey("  ");
    assertThatThrownBy(() -> service.loadReportImageForTenant(tenantUserId, ticketId))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_IMAGE_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "completeTechnicianTicket with MultipartFile: uploads resolution image to tickets/resolutions/ and registers rollback cleanup")
  void completeTechnicianTicket_uploadsResolutionImage() {
    MaintenanceTicket ticket = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    when(staffProfileRepository.findByUserId(techUserId)).thenReturn(Optional.of(activeTech));
    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(ticket));
    when(ticketRepository.save(ticket)).thenReturn(ticket);

    MockMultipartFile resolutionImage =
        new MockMultipartFile("resolutionImage", "fixed.webp", "image/webp", VALID_WEBP_BYTES);
    CompleteTechnicianTicketRequest req =
        CompleteTechnicianTicketRequest.builder().resolutionNotes("Đã sửa xong").build();

    TransactionSynchronizationManager.initSynchronization();
    TicketDetailResponse res =
        service.completeTechnicianTicket(techUserId, ticketId, req, resolutionImage);
    assertThat(res.getStatus()).isEqualTo(TicketStatus.COMPLETED);
    assertThat(res.getResolutionImageFileKey())
        .startsWith("tickets/resolutions/")
        .endsWith(".webp");
    assertThat(res.getResolutionImageUrl())
        .isEqualTo("/api/v1/technician/tickets/" + ticketId + "/resolution-image");
    verify(privateObjectStorage)
        .putObject(eq(res.getResolutionImageFileKey()), eq("image/webp"), eq(VALID_WEBP_BYTES));

    for (TransactionSynchronization sync :
        TransactionSynchronizationManager.getSynchronizations()) {
      sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
    }
    verify(privateObjectStorage).deleteObject(res.getResolutionImageFileKey());
  }

  @Test
  @DisplayName(
      "uploadAdminReportImage / uploadAdminResolutionImage / uploadTechnicianResolutionImage: validates file, uploads, and schedules post-commit delete of old key")
  void uploadTicketImages_validatesAndReplacesOldKey() {
    assertThatThrownBy(() -> service.uploadAdminReportImage(ticketId, null))
        .isInstanceOf(BaseAppException.class)
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.IMAGE_FILE_REQUIRED);

    MaintenanceTicket ticket = sampleTicket(TicketStatus.IN_PROGRESS, activeTech);
    ticket.setReportImageFileKey("tickets/old-report.jpg");
    ticket.setResolutionImageFileKey("tickets/resolutions/old-res.png");

    when(ticketRepository.findByIdForUpdate(ticketId)).thenReturn(Optional.of(ticket));
    when(ticketRepository.save(ticket)).thenReturn(ticket);
    when(staffProfileRepository.findByUserId(techUserId)).thenReturn(Optional.of(activeTech));

    MockMultipartFile newReport =
        new MockMultipartFile("file", "new-scene.jpg", "image/jpeg", VALID_JPEG_BYTES);
    MockMultipartFile newRes =
        new MockMultipartFile("file", "new-res.png", "image/png", VALID_PNG_BYTES);

    TransactionSynchronizationManager.initSynchronization();
    TicketDetailResponse adminReportRes = service.uploadAdminReportImage(ticketId, newReport);
    assertThat(adminReportRes.getReportImageFileKey()).startsWith("tickets/").endsWith(".jpg");
    assertThat(adminReportRes.getReportImageUrl())
        .isEqualTo("/api/v1/admin/tickets/" + ticketId + "/report-image");

    TicketDetailResponse techRes =
        service.uploadTechnicianResolutionImage(techUserId, ticketId, newRes);
    assertThat(techRes.getResolutionImageFileKey())
        .startsWith("tickets/resolutions/")
        .endsWith(".png");

    for (TransactionSynchronization sync :
        TransactionSynchronizationManager.getSynchronizations()) {
      sync.afterCommit();
    }
    verify(privateObjectStorage).deleteObject("tickets/old-report.jpg");
    verify(privateObjectStorage).deleteObject("tickets/resolutions/old-res.png");
  }
}
