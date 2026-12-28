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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uit.dormmanagement.dtos.request.ticket.CompleteTechnicianTicketRequest;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.ticket.TicketDetailResponse;
import com.uit.dormmanagement.dtos.response.ticket.TicketImageContent;
import com.uit.dormmanagement.dtos.response.ticket.TicketSummaryResponse;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.TicketCategory;
import com.uit.dormmanagement.enums.TicketPriority;
import com.uit.dormmanagement.enums.TicketStatus;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.exceptions.AppExceptionHandler;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.TicketErrorCode;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.TicketService;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class TechnicianTicketControllerTest {

  @Mock private TicketService ticketService;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();

  private UUID techUserId;
  private UUID ticketId;
  private TicketSummaryResponse summary;
  private TicketDetailResponse detail;

  @BeforeEach
  void setUp() {
    techUserId = UUID.randomUUID();
    ticketId = UUID.randomUUID();

    UserPrincipal technicianPrincipal =
        UserPrincipal.create(
            User.builder()
                .id(techUserId)
                .email("tech@uit.edu.vn")
                .passwordHash("hashed")
                .role(UserRole.TECHNICIAN)
                .status(UserStatus.ACTIVE)
                .build());

    TechnicianTicketController controller =
        new TechnicianTicketController(ticketService, responseFactory);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(
                principalResolverFor(technicianPrincipal),
                new PageableHandlerMethodArgumentResolver())
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();

    summary =
        TicketSummaryResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0001")
            .roomNumber("P.302")
            .title("Hỏng công tắc")
            .category(TicketCategory.ELECTRIC)
            .priority(TicketPriority.URGENT)
            .status(TicketStatus.ASSIGNED)
            .build();

    detail =
        TicketDetailResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0001")
            .status(TicketStatus.IN_PROGRESS)
            .resolutionNotes("Đã thay công tắc")
            .build();
  }

  @Test
  @DisplayName(
      "GET /api/v1/technician/tickets: returns assigned tickets with and without status filter")
  void getAssignedTickets_returnsPageWithAndWithoutFilter() throws Exception {
    when(ticketService.getTechnicianTickets(eq(techUserId), eq(null), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 10), 1));
    when(ticketService.getTechnicianTickets(
            eq(techUserId), eq(TicketStatus.ASSIGNED), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 10), 1));

    mockMvc
        .perform(get("/api/v1/technician/tickets"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy danh sách công việc được giao thành công"))
        .andExpect(jsonPath("$.data.items[0].ticketCode").value("TK-261226-0001"));

    mockMvc
        .perform(get("/api/v1/technician/tickets").param("status", "ASSIGNED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalElements").value(1));
  }

  @Test
  @DisplayName("GET /api/v1/technician/tickets/{id}: returns detail and maps 404")
  void getAssignedTicketById_returnsDetailAndHandlesNotFound() throws Exception {
    when(ticketService.getTechnicianTicketById(techUserId, ticketId)).thenReturn(detail);

    mockMvc
        .perform(get("/api/v1/technician/tickets/{id}", ticketId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy chi tiết công việc thành công"))
        .andExpect(jsonPath("$.data.id").value(ticketId.toString()));

    UUID missingId = UUID.randomUUID();
    when(ticketService.getTechnicianTicketById(techUserId, missingId))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/technician/tickets/{id}", missingId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("TICKET_404"));
  }

  @Test
  @DisplayName("PATCH /api/v1/technician/tickets/{id}/start: starts ticket and maps 409 conflict")
  void startTicket_startsAndHandlesConflict() throws Exception {
    when(ticketService.startTechnicianTicket(techUserId, ticketId)).thenReturn(detail);

    mockMvc
        .perform(patch("/api/v1/technician/tickets/{id}/start", ticketId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Đã bắt đầu xử lý sự cố"))
        .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

    UUID completedId = UUID.randomUUID();
    when(ticketService.startTechnicianTicket(techUserId, completedId))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_INVALID_STATUS_TRANSITION));

    mockMvc
        .perform(patch("/api/v1/technician/tickets/{id}/start", completedId))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.errorCode").value("TICKET_409_STATUS"));
  }

  @Test
  @DisplayName(
      "PATCH /api/v1/technician/tickets/{id}/complete: supports resolutionNotes, alias resolutionNote, and validates nested parts")
  void completeTicket_supportsAliasAndValidatesParts() throws Exception {
    TicketDetailResponse completed =
        TicketDetailResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0001")
            .status(TicketStatus.COMPLETED)
            .resolutionNotes("Đã thay công tắc")
            .build();
    when(ticketService.completeTechnicianTicket(
            eq(techUserId), eq(ticketId), any(CompleteTechnicianTicketRequest.class)))
        .thenReturn(completed);

    String standardPayload =
        """
        {
          "resolutionNotes": "Đã thay công tắc mới",
          "resolutionImageFileKey": "tickets/done.png",
          "parts": [
            { "name": "Công tắc Sino", "quantity": 1, "unitPrice": 35000 }
          ]
        }
        """;

    mockMvc
        .perform(
            patch("/api/v1/technician/tickets/{id}/complete", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(standardPayload))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Hoàn thành xử lý sự cố thành công"))
        .andExpect(jsonPath("$.data.status").value("COMPLETED"));

    String aliasPayload =
        """
        {
          "resolutionNote": "Hoàn tất bằng alias"
        }
        """;

    mockMvc
        .perform(
            patch("/api/v1/technician/tickets/{id}/complete", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aliasPayload))
        .andExpect(status().isOk());

    ArgumentCaptor<CompleteTechnicianTicketRequest> captor =
        ArgumentCaptor.forClass(CompleteTechnicianTicketRequest.class);
    verify(ticketService, org.mockito.Mockito.times(2))
        .completeTechnicianTicket(eq(techUserId), eq(ticketId), captor.capture());
    assertThat(captor.getAllValues().get(1).getResolutionNotes()).isEqualTo("Hoàn tất bằng alias");

    // Blank resolutionNotes
    mockMvc
        .perform(
            patch("/api/v1/technician/tickets/{id}/complete", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resolutionNotes\":\"   \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items.resolutionNotes").exists());

    // Invalid nested parts: blank name, quantity 0, negative unitPrice
    String invalidPartsPayload =
        """
        {
          "resolutionNotes": "Đã sửa",
          "parts": [
            { "name": " ", "quantity": 0, "unitPrice": -1000 }
          ]
        }
        """;
    mockMvc
        .perform(
            patch("/api/v1/technician/tickets/{id}/complete", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidPartsPayload))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items['parts[0].name']").exists())
        .andExpect(jsonPath("$.items['parts[0].quantity']").exists())
        .andExpect(jsonPath("$.items['parts[0].unitPrice']").exists());

    // Invalid nested part: null unitPrice
    String nullUnitPricePayload =
        """
        {
          "resolutionNotes": "Đã sửa",
          "parts": [
            { "name": "Công tắc", "quantity": 1, "unitPrice": null }
          ]
        }
        """;
    mockMvc
        .perform(
            patch("/api/v1/technician/tickets/{id}/complete", ticketId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(nullUnitPricePayload))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items['parts[0].unitPrice']").exists());
  }

  @Test
  @DisplayName(
      "PATCH /api/v1/technician/tickets/{id}/complete multipart: completes ticket with resolutionImage")
  void completeTicketWithImage_acceptsMultipart() throws Exception {
    TicketDetailResponse completed =
        TicketDetailResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0001")
            .status(TicketStatus.COMPLETED)
            .resolutionNotes("Đã thay công tắc")
            .resolutionImageUrl("/api/v1/technician/tickets/" + ticketId + "/resolution-image")
            .build();
    when(ticketService.completeTechnicianTicket(
            eq(techUserId),
            eq(ticketId),
            any(CompleteTechnicianTicketRequest.class),
            any(MultipartFile.class)))
        .thenReturn(completed);

    MockMultipartFile dataPart =
        new MockMultipartFile(
            "data",
            "",
            MediaType.APPLICATION_JSON_VALUE,
            "{\"resolutionNotes\":\"Đã thay công tắc\"}".getBytes());
    MockMultipartFile imagePart =
        new MockMultipartFile("resolutionImage", "done.png", "image/png", new byte[] {1, 2, 3});

    mockMvc
        .perform(
            multipart(HttpMethod.PATCH, "/api/v1/technician/tickets/{id}/complete", ticketId)
                .file(dataPart)
                .file(imagePart))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Hoàn thành xử lý sự cố thành công"))
        .andExpect(jsonPath("$.data.status").value("COMPLETED"));
  }

  @Test
  @DisplayName("POST /api/v1/technician/tickets/{id}/resolution-image and GET/HEAD image endpoints")
  void technicianImageEndpoints_workAsExpected() throws Exception {
    byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47};
    when(ticketService.uploadTechnicianResolutionImage(
            eq(techUserId), eq(ticketId), any(MultipartFile.class)))
        .thenReturn(detail);
    when(ticketService.loadReportImageForTechnician(techUserId, ticketId))
        .thenReturn(
            new TicketImageContent(
                new ByteArrayResource(png), "image/png", png.length, "TK-001-report.png"));
    when(ticketService.loadResolutionImageForTechnician(techUserId, ticketId))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_IMAGE_NOT_FOUND));

    MockMultipartFile file = new MockMultipartFile("file", "done.png", "image/png", png);
    mockMvc
        .perform(multipart("/api/v1/technician/tickets/{id}/resolution-image", ticketId).file(file))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Tải lên ảnh nghiệm thu sự cố thành công"));

    mockMvc
        .perform(get("/api/v1/technician/tickets/{id}/report-image", ticketId))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.IMAGE_PNG))
        .andExpect(content().bytes(png));

    mockMvc
        .perform(head("/api/v1/technician/tickets/{id}/report-image", ticketId))
        .andExpect(status().isOk());

    mockMvc
        .perform(get("/api/v1/technician/tickets/{id}/resolution-image", ticketId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("TICKET_404_IMAGE"));
  }

  @Test
  @DisplayName("All TechnicianTicketController endpoints enforce TECHNICIAN role via @PreAuthorize")
  void allEndpoints_requireTechnicianRole() throws Exception {
    List<Method> endpoints =
        List.of(
            TechnicianTicketController.class.getMethod(
                "getAssignedTickets", UserPrincipal.class, TicketStatus.class, Pageable.class),
            TechnicianTicketController.class.getMethod(
                "getAssignedTicketById", UserPrincipal.class, UUID.class),
            TechnicianTicketController.class.getMethod(
                "startTicket", UserPrincipal.class, UUID.class),
            TechnicianTicketController.class.getMethod(
                "completeTicket",
                UserPrincipal.class,
                UUID.class,
                CompleteTechnicianTicketRequest.class),
            TechnicianTicketController.class.getMethod(
                "completeTicketWithImage",
                UserPrincipal.class,
                UUID.class,
                CompleteTechnicianTicketRequest.class,
                MultipartFile.class),
            TechnicianTicketController.class.getMethod(
                "uploadResolutionImage", UserPrincipal.class, UUID.class, MultipartFile.class),
            TechnicianTicketController.class.getMethod(
                "getReportImage", UserPrincipal.class, UUID.class, HttpMethod.class),
            TechnicianTicketController.class.getMethod(
                "getResolutionImage", UserPrincipal.class, UUID.class, HttpMethod.class));

    for (Method method : endpoints) {
      PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
      assertThat(annotation).as("Missing @PreAuthorize on %s", method.getName()).isNotNull();
      assertThat(annotation.value()).isEqualTo("hasRole('TECHNICIAN')");
    }

    verifyNoInteractions(ticketService);
  }

  private static HandlerMethodArgumentResolver principalResolverFor(UserPrincipal principal) {
    return new HandlerMethodArgumentResolver() {
      @Override
      public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
            && UserPrincipal.class.isAssignableFrom(parameter.getParameterType());
      }

      @Override
      public Object resolveArgument(
          MethodParameter parameter,
          ModelAndViewContainer mavContainer,
          NativeWebRequest webRequest,
          WebDataBinderFactory binderFactory) {
        return principal;
      }
    };
  }
}
