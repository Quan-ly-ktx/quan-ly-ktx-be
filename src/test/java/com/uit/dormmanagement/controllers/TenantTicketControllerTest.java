package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uit.dormmanagement.dtos.request.ticket.CreateTenantTicketRequest;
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
class TenantTicketControllerTest {

  @Mock private TicketService ticketService;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();

  private UUID tenantUserId;
  private UUID roomId;
  private UUID ticketId;
  private TicketSummaryResponse summary;
  private TicketDetailResponse detail;

  @BeforeEach
  void setUp() {
    tenantUserId = UUID.randomUUID();
    roomId = UUID.randomUUID();
    ticketId = UUID.randomUUID();

    UserPrincipal tenantPrincipal =
        UserPrincipal.create(
            User.builder()
                .id(tenantUserId)
                .email("tenant@uit.edu.vn")
                .passwordHash("hashed")
                .role(UserRole.TENANT)
                .status(UserStatus.ACTIVE)
                .build());

    TenantTicketController controller = new TenantTicketController(ticketService, responseFactory);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(
                principalResolverFor(tenantPrincipal), new PageableHandlerMethodArgumentResolver())
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();

    summary =
        TicketSummaryResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0005")
            .roomNumber("P.302")
            .title("Hỏng vòi nước")
            .category(TicketCategory.WATER)
            .priority(TicketPriority.HIGH)
            .status(TicketStatus.UNASSIGNED)
            .build();

    detail =
        TicketDetailResponse.builder()
            .id(ticketId)
            .ticketCode("TK-261226-0005")
            .roomId(roomId)
            .title("Hỏng vòi nước")
            .description("Vòi bị rò rỉ")
            .category(TicketCategory.WATER)
            .priority(TicketPriority.HIGH)
            .status(TicketStatus.UNASSIGNED)
            .build();
  }

  @Test
  @DisplayName(
      "POST /api/v1/tenant/tickets: accepts multipart with/without image, validates fields, and maps domain errors")
  void createTicket_handlesMultipartValidationAndErrors() throws Exception {
    MockMultipartFile image =
        new MockMultipartFile("reportImage", "leak.png", "image/png", new byte[] {1, 2, 3});

    when(ticketService.createTenantTicket(
            eq(tenantUserId), any(CreateTenantTicketRequest.class), any(MultipartFile.class)))
        .thenReturn(detail);

    mockMvc
        .perform(
            multipart("/api/v1/tenant/tickets")
                .file(image)
                .param("roomId", roomId.toString())
                .param("title", "Hỏng vòi nước")
                .param("description", "Vòi bị rò rỉ")
                .param("category", "WATER")
                .param("priority", "HIGH"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.httpStatus").value(201))
        .andExpect(jsonPath("$.message").value("Báo hỏng vật tư thành công"))
        .andExpect(jsonPath("$.data.ticketCode").value("TK-261226-0005"));

    // Without reportImage file
    when(ticketService.createTenantTicket(
            eq(tenantUserId), any(CreateTenantTicketRequest.class), isNull()))
        .thenReturn(detail);

    mockMvc
        .perform(
            multipart("/api/v1/tenant/tickets")
                .param("roomId", roomId.toString())
                .param("title", "Hỏng vòi nước")
                .param("description", "Vòi bị rò rỉ")
                .param("category", "WATER")
                .param("priority", "HIGH"))
        .andExpect(status().isCreated());
    verify(ticketService)
        .createTenantTicket(eq(tenantUserId), any(CreateTenantTicketRequest.class), isNull());

    // Missing required fields -> 400 WEB_400_VAL
    mockMvc
        .perform(multipart("/api/v1/tenant/tickets"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items.roomId").exists())
        .andExpect(jsonPath("$.items.title").exists())
        .andExpect(jsonPath("$.items.description").exists())
        .andExpect(jsonPath("$.items.category").exists())
        .andExpect(jsonPath("$.items.priority").exists());

    // Domain 403 room access denied
    when(ticketService.createTenantTicket(
            eq(tenantUserId), any(CreateTenantTicketRequest.class), isNull()))
        .thenThrow(new BaseAppException(TicketErrorCode.TENANT_ROOM_ACCESS_DENIED));

    mockMvc
        .perform(
            multipart("/api/v1/tenant/tickets")
                .param("roomId", roomId.toString())
                .param("title", "Hỏng vòi nước")
                .param("description", "Vòi bị rò rỉ")
                .param("category", "WATER")
                .param("priority", "HIGH"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.errorCode").value("TICKET_403_ROOM"));

    // Domain 400 unsupported image format
    when(ticketService.createTenantTicket(
            eq(tenantUserId), any(CreateTenantTicketRequest.class), any(MultipartFile.class)))
        .thenThrow(new BaseAppException(TicketErrorCode.UNSUPPORTED_REPORT_IMAGE_FORMAT));

    mockMvc
        .perform(
            multipart("/api/v1/tenant/tickets")
                .file(image)
                .param("roomId", roomId.toString())
                .param("title", "Hỏng vòi nước")
                .param("description", "Vòi bị rò rỉ")
                .param("category", "WATER")
                .param("priority", "HIGH"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("TICKET_400_IMAGE_FORMAT"));
  }

  @Test
  @DisplayName("GET /api/v1/tenant/tickets: returns paginated tenant ticket history")
  void getMyTickets_returnsPage() throws Exception {
    when(ticketService.getTenantTickets(eq(tenantUserId), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 10), 1));

    mockMvc
        .perform(get("/api/v1/tenant/tickets"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy lịch sử báo cáo sự cố thành công"))
        .andExpect(jsonPath("$.data.items[0].ticketCode").value("TK-261226-0005"));
  }

  @Test
  @DisplayName("GET /api/v1/tenant/tickets/{id}: returns detail and maps 404 TICKET_404")
  void getMyTicketById_returnsDetailAndHandlesNotFound() throws Exception {
    when(ticketService.getTenantTicketById(tenantUserId, ticketId)).thenReturn(detail);

    mockMvc
        .perform(get("/api/v1/tenant/tickets/{id}", ticketId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy chi tiết báo cáo sự cố thành công"))
        .andExpect(jsonPath("$.data.id").value(ticketId.toString()));

    UUID missingId = UUID.randomUUID();
    when(ticketService.getTenantTicketById(tenantUserId, missingId))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/tenant/tickets/{id}", missingId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("TICKET_404"));
  }

  @Test
  @DisplayName("GET/HEAD /api/v1/tenant/tickets/{id}/report-image and resolution-image")
  void getMyTicketImages_streamsAndHandlesNotFound() throws Exception {
    byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47};
    when(ticketService.loadReportImageForTenant(tenantUserId, ticketId))
        .thenReturn(
            new TicketImageContent(
                new ByteArrayResource(png), "image/png", png.length, "TK-005-report.png"));
    when(ticketService.loadResolutionImageForTenant(tenantUserId, ticketId))
        .thenThrow(new BaseAppException(TicketErrorCode.TICKET_IMAGE_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/tenant/tickets/{id}/report-image", ticketId))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.IMAGE_PNG))
        .andExpect(content().bytes(png));

    mockMvc
        .perform(head("/api/v1/tenant/tickets/{id}/report-image", ticketId))
        .andExpect(status().isOk());

    mockMvc
        .perform(get("/api/v1/tenant/tickets/{id}/resolution-image", ticketId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("TICKET_404_IMAGE"));
  }

  @Test
  @DisplayName("All TenantTicketController endpoints enforce TENANT role via @PreAuthorize")
  void allEndpoints_requireTenantRole() throws Exception {
    List<Method> endpoints =
        List.of(
            TenantTicketController.class.getMethod(
                "createTicket",
                UserPrincipal.class,
                CreateTenantTicketRequest.class,
                MultipartFile.class),
            TenantTicketController.class.getMethod(
                "getMyTickets", UserPrincipal.class, Pageable.class),
            TenantTicketController.class.getMethod(
                "getMyTicketById", UserPrincipal.class, UUID.class),
            TenantTicketController.class.getMethod(
                "getMyReportImage", UserPrincipal.class, UUID.class, HttpMethod.class),
            TenantTicketController.class.getMethod(
                "getMyResolutionImage", UserPrincipal.class, UUID.class, HttpMethod.class));

    for (Method method : endpoints) {
      PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
      assertThat(annotation).as("Missing @PreAuthorize on %s", method.getName()).isNotNull();
      assertThat(annotation.value()).isEqualTo("hasRole('TENANT')");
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
