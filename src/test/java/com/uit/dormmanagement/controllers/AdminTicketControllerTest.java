package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uit.dormmanagement.dtos.request.ticket.AssignTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.CreateTicketRequest;
import com.uit.dormmanagement.dtos.request.ticket.UpdateTicketRequest;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketImageContent;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import com.uit.dormmanagement.exceptions.AppExceptionHandler;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.TicketErrorCode;
import com.uit.dormmanagement.services.TicketService;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class AdminTicketControllerTest {

  @Mock private TicketService ticketService;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();

  private UUID ticketId;
  private UUID roomId;
  private UUID tenantId;
  private UUID techStaffId;
  private TicketSummaryResponse summary;
  private TicketDetailResponse detail;

  @BeforeEach
  void setUp() {
    AdminTicketController controller = new AdminTicketController(ticketService, responseFactory);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();

    ticketId = UUID.randomUUID();
    roomId = UUID.randomUUID();
    tenantId = UUID.randomUUID();
    techStaffId = UUID.randomUUID();

    summary =
        TicketSummaryResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0001")
            .roomNumber("P.302")
            .bedCode("G01")
            .reporterName("Nguyen Van A")
            .title("Hỏng bóng đèn")
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.HIGH)
            .status(TicketStatus.UNASSIGNED)
            .createdAt(Instant.parse("2026-12-26T02:00:00Z"))
            .build();

    detail =
        TicketDetailResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0001")
            .roomId(roomId)
            .roomNumber("P.302")
            .floor(3)
            .reporterTenantId(tenantId)
            .reporterName("Nguyen Van A")
            .title("Hỏng bóng đèn")
            .description("Đèn chớp nháy")
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.HIGH)
            .status(TicketStatus.ASSIGNED)
            .assigneeStaffId(techStaffId)
            .assigneeName("Tran Ky Thuat")
            .createdAt(Instant.parse("2026-12-26T02:00:00Z"))
            .updatedAt(Instant.parse("2026-12-26T02:00:00Z"))
            .build();
  }

  @Test
  @DisplayName("GET /api/v1/admin/tickets: returns paginated tickets with filter parameters")
  void getTickets_returnsPaginatedTickets() throws Exception {
    Instant fromDate = Instant.parse("2026-12-01T00:00:00Z");
    Instant toDate = Instant.parse("2026-12-31T23:59:59Z");
    when(ticketService.getTickets(
            any(Pageable.class),
            eq(TicketStatus.UNASSIGNED),
            eq(TicketPriority.HIGH),
            eq(TicketCategory.ELECTRIC),
            eq(techStaffId),
            eq(fromDate),
            eq(toDate),
            eq("P.302")))
        .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 10), 1));

    mockMvc
        .perform(
            get("/api/v1/admin/tickets")
                .param("page", "0")
                .param("size", "10")
                .param("status", "UNASSIGNED")
                .param("priority", "HIGH")
                .param("category", "ELECTRIC")
                .param("assigneeStaffId", techStaffId.toString())
                .param("fromDate", fromDate.toString())
                .param("toDate", toDate.toString())
                .param("search", "P.302"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Lấy danh sách sự cố thành công"))
        .andExpect(jsonPath("$.data.items[0].ticketCode").value("TK-261226-0001"))
        .andExpect(jsonPath("$.data.totalElements").value(1));
  }

  @Test
  @DisplayName("GET /api/v1/admin/tickets/{id}: returns detail and maps 404 TICKET_404")
  void getTicketById_returnsDetailAndHandlesNotFound() throws Exception {
    when(ticketService.getTicketById(ticketId)).thenReturn(detail);

    mockMvc
        .perform(get("/api/v1/admin/tickets/{id}", ticketId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.data.id").value(ticketId.toString()))
        .andExpect(jsonPath("$.data.ticketCode").value("TK-261226-0001"));

    UUID missingId = UUID.randomUUID();
    when(ticketService.getTicketById(missingId))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/admin/tickets/{id}", missingId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("TICKET_404"));
  }

  @Test
  @DisplayName("POST /api/v1/admin/tickets: creates ticket with 201 and validates payload")
  void createTicket_createsAndValidatesRequest() throws Exception {
    when(ticketService.createTicket(any(CreateTicketRequest.class))).thenReturn(detail);

    String validBody =
        """
        {
          "roomId": "%s",
          "reporterTenantId": "%s",
          "title": "Hỏng bóng đèn",
          "description": "Đèn chớp nháy",
          "category": "ELECTRIC",
          "priority": "HIGH"
        }
        """
            .formatted(roomId, tenantId);

    mockMvc
        .perform(
            post("/api/v1/admin/tickets")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.httpStatus").value(201))
        .andExpect(jsonPath("$.message").value("Tạo sự cố thành công"))
        .andExpect(jsonPath("$.data.ticketCode").value("TK-261226-0001"));

    mockMvc
        .perform(
            post("/api/v1/admin/tickets").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items.roomId").exists())
        .andExpect(jsonPath("$.items.reporterTenantId").exists())
        .andExpect(jsonPath("$.items.title").exists())
        .andExpect(jsonPath("$.items.description").exists())
        .andExpect(jsonPath("$.items.category").exists())
        .andExpect(jsonPath("$.items.priority").exists());
  }

  @Test
  @DisplayName("PATCH /api/v1/admin/tickets/{id}/assign: assigns, validates, and maps 409 conflict")
  void assignTicket_assignsValidatesAndHandlesConflict() throws Exception {
    when(ticketService.assignTicket(eq(ticketId), any(AssignTicketRequest.class)))
        .thenReturn(detail);

    mockMvc
        .perform(
            patch("/api/v1/admin/tickets/{id}/assign", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"assigneeStaffId\":\"" + techStaffId + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Phân công sự cố thành công"))
        .andExpect(jsonPath("$.data.status").value("ASSIGNED"));

    mockMvc
        .perform(
            patch("/api/v1/admin/tickets/{id}/assign", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items.assigneeStaffId").exists());

    UUID conflictId = UUID.randomUUID();
    when(ticketService.assignTicket(eq(conflictId), any(AssignTicketRequest.class)))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION));

    mockMvc
        .perform(
            patch("/api/v1/admin/tickets/{id}/assign", conflictId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"assigneeStaffId\":\"" + techStaffId + "\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.errorCode").value("TICKET_409_STATUS"));
  }

  @Test
  @DisplayName("PUT /api/v1/admin/tickets/{id}: updates ticket and rejects notes over 5000 chars")
  void updateTicket_updatesAndValidatesLength() throws Exception {
    when(ticketService.updateTicket(eq(ticketId), any(UpdateTicketRequest.class)))
        .thenReturn(detail);

    mockMvc
        .perform(
            put("/api/v1/admin/tickets/{id}", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"assigneeStaffId\":\"" + techStaffId + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Cập nhật sự cố thành công"));

    String tooLongNotes = "a".repeat(5001);
    mockMvc
        .perform(
            put("/api/v1/admin/tickets/{id}", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resolutionNotes\":\"" + tooLongNotes + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items.resolutionNotes").exists());
  }

  @Test
  @DisplayName(
      "PATCH /api/v1/admin/tickets/{id}/status: updates status and rejects missing status param")
  void updateTicketStatus_updatesAndValidatesRequiredParam() throws Exception {
    when(ticketService.updateTicketStatus(ticketId, TicketStatus.IN_PROGRESS)).thenReturn(detail);

    mockMvc
        .perform(
            patch("/api/v1/admin/tickets/{id}/status", ticketId).param("status", "IN_PROGRESS"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Cập nhật trạng thái sự cố thành công"));

    verify(ticketService).updateTicketStatus(ticketId, TicketStatus.IN_PROGRESS);

    mockMvc
        .perform(patch("/api/v1/admin/tickets/{id}/status", ticketId))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400"));
  }

  @Test
  @DisplayName("PATCH /api/v1/admin/tickets/{id}/resolution: adds resolution and maps conflict")
  void addResolution_addsAndHandlesConflict() throws Exception {
    when(ticketService.addResolution(eq(ticketId), any(UpdateTicketRequest.class)))
        .thenReturn(detail);

    mockMvc
        .perform(
            patch("/api/v1/admin/tickets/{id}/resolution", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resolutionNotes\":\"Đã thay đèn\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Thêm kết quả xử lý thành công"));

    UUID completedId = UUID.randomUUID();
    when(ticketService.addResolution(eq(completedId), any(UpdateTicketRequest.class)))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION));

    mockMvc
        .perform(
            patch("/api/v1/admin/tickets/{id}/resolution", completedId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resolutionNotes\":\"Ghi chú mới\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.errorCode").value("TICKET_409_STATUS"));
  }

  @Test
  @DisplayName(
      "GET/HEAD /api/v1/admin/tickets/{id}/report-image and resolution-image: streams or returns 404")
  void getTicketImages_streamsAndHandlesNotFound() throws Exception {
    byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47};
    when(ticketService.loadReportImageForAdmin(ticketId))
        .thenReturn(
            new TicketImageContent(
                new ByteArrayResource(png), "image/png", png.length, "TK-001-report.png"));
    when(ticketService.loadResolutionImageForAdmin(ticketId))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_IMAGE_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/admin/tickets/{id}/report-image", ticketId))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.IMAGE_PNG))
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    org.hamcrest.Matchers.containsString("inline")))
        .andExpect(content().bytes(png));

    mockMvc
        .perform(head("/api/v1/admin/tickets/{id}/report-image", ticketId))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.IMAGE_PNG));

    mockMvc
        .perform(get("/api/v1/admin/tickets/{id}/resolution-image", ticketId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("TICKET_404_IMAGE"));
  }

  @Test
  @DisplayName(
      "POST /api/v1/admin/tickets/{id}/report-image and resolution-image: uploads multipart file")
  void uploadTicketImages_uploadsAndHandlesMissingFile() throws Exception {
    MockMultipartFile file =
        new MockMultipartFile("file", "scene.png", "image/png", new byte[] {1, 2, 3});
    when(ticketService.uploadAdminReportImage(eq(ticketId), any(MultipartFile.class)))
        .thenReturn(detail);
    when(ticketService.uploadAdminResolutionImage(eq(ticketId), eq(null)))
        .thenThrow(new BaseAppException(TicketErrorCode.IMAGE_FILE_REQUIRED));

    mockMvc
        .perform(multipart("/api/v1/admin/tickets/{id}/report-image", ticketId).file(file))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Tải lên ảnh hiện trường sự cố thành công"));

    mockMvc
        .perform(multipart("/api/v1/admin/tickets/{id}/resolution-image", ticketId))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("TICKET_400_IMAGE_REQUIRED"));
  }

  @Test
  @DisplayName("All AdminTicketController endpoints enforce MANAGER role via @PreAuthorize")
  void allEndpoints_requireManagerRole() throws Exception {
    List<Method> endpoints =
        List.of(
            AdminTicketController.class.getMethod(
                "getTickets",
                Pageable.class,
                TicketStatus.class,
                TicketPriority.class,
                TicketCategory.class,
                UUID.class,
                Instant.class,
                Instant.class,
                String.class),
            AdminTicketController.class.getMethod("getTicketById", UUID.class),
            AdminTicketController.class.getMethod("createTicket", CreateTicketRequest.class),
            AdminTicketController.class.getMethod(
                "assignTicket", UUID.class, AssignTicketRequest.class),
            AdminTicketController.class.getMethod(
                "updateTicket", UUID.class, UpdateTicketRequest.class),
            AdminTicketController.class.getMethod(
                "updateTicketStatus", UUID.class, TicketStatus.class),
            AdminTicketController.class.getMethod(
                "addResolution", UUID.class, UpdateTicketRequest.class),
            AdminTicketController.class.getMethod("getReportImage", UUID.class, HttpMethod.class),
            AdminTicketController.class.getMethod(
                "getResolutionImage", UUID.class, HttpMethod.class),
            AdminTicketController.class.getMethod(
                "uploadReportImage", UUID.class, MultipartFile.class),
            AdminTicketController.class.getMethod(
                "uploadResolutionImage", UUID.class, MultipartFile.class));

    for (Method method : endpoints) {
      PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
      assertThat(annotation).as("Missing @PreAuthorize on %s", method.getName()).isNotNull();
      assertThat(annotation.value()).isEqualTo("hasRole('MANAGER')");
    }

    verifyNoInteractions(ticketService);
  }
}
