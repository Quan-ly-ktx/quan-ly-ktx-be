package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.portal.RoommateSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantActiveRoomResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantDebtSummaryResponse;
import com.uit.dormmanagement.dtos.response.portal.TenantRoomCardResponse;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.GenderPolicy;
import com.uit.dormmanagement.enums.ResidentStatus;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.exceptions.AppExceptionHandler;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.TenantErrorCode;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.TenantPortalService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@ExtendWith(MockitoExtension.class)
class TenantPortalControllerTest {

  @Mock private TenantPortalService tenantPortalService;

  @InjectMocks private TenantPortalController controller;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();
  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  private UUID tenantUserId;
  private UUID tenantId;

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(controller, "responseFactory", responseFactory);

    tenantUserId = UUID.randomUUID();
    tenantId = UUID.randomUUID();

    UserPrincipal tenantPrincipal =
        UserPrincipal.create(
            User.builder()
                .id(tenantUserId)
                .email("tenant.portal@uit.edu.vn")
                .passwordHash("hashed")
                .role(UserRole.TENANT)
                .status(UserStatus.ACTIVE)
                .build());

    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(principalResolverFor(tenantPrincipal))
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();
  }

  @Test
  @DisplayName(
      "GET /api/v1/tenant/portal/room-card: ACTIVE resident receives 200 with strict roommate whitelist")
  void getRoomCard_activeResident_returns200WithRoommatesWhitelist() throws Exception {
    UUID roomId = UUID.randomUUID();
    UUID bedId = UUID.randomUUID();
    UUID contractId = UUID.randomUUID();

    TenantRoomCardResponse activeCard =
        TenantRoomCardResponse.builder()
            .tenantId(tenantId)
            .tenantCode("NT-2026-001")
            .fullName("Nguyễn Văn A")
            .residentStatus(ResidentStatus.ACTIVE)
            .hasActiveResidency(true)
            .statusMessage(null)
            .hasHistoryAccess(true)
            .currentRoom(
                TenantActiveRoomResponse.builder()
                    .roomId(roomId)
                    .roomNumber("P.301")
                    .floor(3)
                    .genderPolicy(GenderPolicy.MALE)
                    .totalBeds(4)
                    .occupiedBeds(3)
                    .bedId(bedId)
                    .bedCode("G01")
                    .contractId(contractId)
                    .contractCode("HD-2026-0001")
                    .startDate(LocalDate.of(2026, 9, 1))
                    .effectiveEndDate(LocalDate.of(2027, 8, 31))
                    .remainingDays(294L)
                    .effectiveMonthlyRent(new BigDecimal("1650000"))
                    .roommates(
                        List.of(
                            new RoommateSummaryResponse("Trần Thị B", "G02"),
                            new RoommateSummaryResponse("Lê Văn C", "G03")))
                    .build())
            .debtSummary(
                TenantDebtSummaryResponse.builder()
                    .debtInvoiceCount(1L)
                    .debtAmount(new BigDecimal("1650000"))
                    .overdueInvoiceCount(0L)
                    .overdueAmount(BigDecimal.ZERO)
                    .pendingConfirmationCount(0L)
                    .pendingConfirmationAmount(BigDecimal.ZERO)
                    .nearestDueDate(LocalDate.of(2026, 11, 15))
                    .build())
            .unreadNotificationCount(2L)
            .build();

    when(tenantPortalService.getRoomCard(tenantUserId)).thenReturn(activeCard);

    String responseJson =
        mockMvc
            .perform(get("/api/v1/tenant/portal/room-card"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.httpStatus").value(200))
            .andExpect(jsonPath("$.message").value("Lấy thông tin thẻ phòng điện tử thành công"))
            .andExpect(jsonPath("$.data.tenantId").value(tenantId.toString()))
            .andExpect(jsonPath("$.data.tenantCode").value("NT-2026-001"))
            .andExpect(jsonPath("$.data.fullName").value("Nguyễn Văn A"))
            .andExpect(jsonPath("$.data.residentStatus").value("ACTIVE"))
            .andExpect(jsonPath("$.data.hasActiveResidency").value(true))
            .andExpect(jsonPath("$.data.statusMessage").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.data.hasHistoryAccess").value(true))
            .andExpect(jsonPath("$.data.currentRoom.roomId").value(roomId.toString()))
            .andExpect(jsonPath("$.data.currentRoom.roomNumber").value("P.301"))
            .andExpect(jsonPath("$.data.currentRoom.floor").value(3))
            .andExpect(jsonPath("$.data.currentRoom.genderPolicy").value("MALE"))
            .andExpect(jsonPath("$.data.currentRoom.totalBeds").value(4))
            .andExpect(jsonPath("$.data.currentRoom.occupiedBeds").value(3))
            .andExpect(jsonPath("$.data.currentRoom.bedId").value(bedId.toString()))
            .andExpect(jsonPath("$.data.currentRoom.bedCode").value("G01"))
            .andExpect(jsonPath("$.data.currentRoom.contractId").value(contractId.toString()))
            .andExpect(jsonPath("$.data.currentRoom.contractCode").value("HD-2026-0001"))
            .andExpect(jsonPath("$.data.currentRoom.startDate").value("2026-09-01"))
            .andExpect(jsonPath("$.data.currentRoom.effectiveEndDate").value("2027-08-31"))
            .andExpect(jsonPath("$.data.currentRoom.remainingDays").value(294))
            .andExpect(jsonPath("$.data.currentRoom.effectiveMonthlyRent").value(1650000))
            .andExpect(jsonPath("$.data.currentRoom.roommates.length()").value(2))
            .andExpect(jsonPath("$.data.currentRoom.roommates[0].fullName").value("Trần Thị B"))
            .andExpect(jsonPath("$.data.currentRoom.roommates[0].bedCode").value("G02"))
            .andExpect(jsonPath("$.data.currentRoom.roommates[1].fullName").value("Lê Văn C"))
            .andExpect(jsonPath("$.data.currentRoom.roommates[1].bedCode").value("G03"))
            .andExpect(jsonPath("$.data.debtSummary.debtInvoiceCount").value(1))
            .andExpect(jsonPath("$.data.debtSummary.debtAmount").value(1650000))
            .andExpect(jsonPath("$.data.debtSummary.nearestDueDate").value("2026-11-15"))
            .andExpect(jsonPath("$.data.unreadNotificationCount").value(2))
            .andReturn()
            .getResponse()
            .getContentAsString();

    JsonNode roommatesNode =
        jsonMapper.readTree(responseJson).path("data").path("currentRoom").path("roommates");
    assertThat(roommatesNode.isArray()).isTrue();
    assertThat(roommatesNode).hasSize(2);
    for (JsonNode roommate : roommatesNode) {
      List<String> keys = new ArrayList<>();
      roommate.fieldNames().forEachRemaining(keys::add);
      assertThat(keys).containsExactlyInAnyOrder("fullName", "bedCode");
    }

    verify(tenantPortalService).getRoomCard(tenantUserId);
    verifyNoMoreInteractions(tenantPortalService);
  }

  @Test
  @DisplayName(
      "GET /api/v1/tenant/portal/room-card: CHECKED_OUT resident receives 200 with null currentRoom")
  void getRoomCard_checkedOutResident_returns200WithNullCurrentRoom() throws Exception {
    String statusMessage =
        "Không có hợp đồng cư trú hiện hành. Bạn vẫn có thể tra cứu hợp đồng cũ, hóa đơn và thông báo cá nhân.";

    TenantRoomCardResponse checkedOutCard =
        TenantRoomCardResponse.builder()
            .tenantId(tenantId)
            .tenantCode("NT-2026-002")
            .fullName("Lê Văn C")
            .residentStatus(ResidentStatus.CHECKED_OUT)
            .hasActiveResidency(false)
            .statusMessage(statusMessage)
            .hasHistoryAccess(true)
            .currentRoom(null)
            .debtSummary(
                TenantDebtSummaryResponse.builder()
                    .debtInvoiceCount(1L)
                    .debtAmount(new BigDecimal("1400000"))
                    .overdueInvoiceCount(1L)
                    .overdueAmount(new BigDecimal("1400000"))
                    .pendingConfirmationCount(0L)
                    .pendingConfirmationAmount(BigDecimal.ZERO)
                    .nearestDueDate(LocalDate.of(2026, 10, 5))
                    .build())
            .unreadNotificationCount(3L)
            .build();

    when(tenantPortalService.getRoomCard(tenantUserId)).thenReturn(checkedOutCard);

    mockMvc
        .perform(get("/api/v1/tenant/portal/room-card"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.data.residentStatus").value("CHECKED_OUT"))
        .andExpect(jsonPath("$.data.hasActiveResidency").value(false))
        .andExpect(jsonPath("$.data.currentRoom").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.hasHistoryAccess").value(true))
        .andExpect(jsonPath("$.data.statusMessage").value(statusMessage))
        .andExpect(jsonPath("$.data.debtSummary.debtInvoiceCount").value(1))
        .andExpect(jsonPath("$.data.debtSummary.overdueInvoiceCount").value(1))
        .andExpect(jsonPath("$.data.debtSummary.debtAmount").value(1400000))
        .andExpect(jsonPath("$.data.unreadNotificationCount").value(3));

    verify(tenantPortalService).getRoomCard(tenantUserId);
    verifyNoMoreInteractions(tenantPortalService);
  }

  @Test
  @DisplayName("GET /api/v1/tenant/portal/room-card: missing tenant returns 404 TENANT_404")
  void getRoomCard_tenantNotFound_returns404() throws Exception {
    when(tenantPortalService.getRoomCard(tenantUserId))
        .thenThrow(new BaseAppException(TenantErrorCode.TENANT_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/tenant/portal/room-card"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.httpStatus").value(404))
        .andExpect(jsonPath("$.errorCode").value("TENANT_404"))
        .andExpect(jsonPath("$.message").value(TenantErrorCode.TENANT_NOT_FOUND.getMessage()))
        .andExpect(jsonPath("$.path").value("/api/v1/tenant/portal/room-card"));

    verify(tenantPortalService).getRoomCard(tenantUserId);
    verifyNoMoreInteractions(tenantPortalService);
  }

  private static HandlerMethodArgumentResolver principalResolverFor(UserPrincipal principal) {
    return new HandlerMethodArgumentResolver() {
      @Override
      public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
            && parameter.getParameterType().isAssignableFrom(UserPrincipal.class);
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
