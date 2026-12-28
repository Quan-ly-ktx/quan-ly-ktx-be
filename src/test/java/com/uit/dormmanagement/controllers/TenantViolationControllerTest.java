package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.violation.ViolationDetailResponse;
import com.uit.dormmanagement.entities.User;
import com.uit.dormmanagement.enums.UserRole;
import com.uit.dormmanagement.enums.UserStatus;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.AppExceptionHandler;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.ViolationErrorCode;
import com.uit.dormmanagement.security.UserPrincipal;
import com.uit.dormmanagement.services.ViolationService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@ExtendWith(MockitoExtension.class)
class TenantViolationControllerTest {

  @Mock private ViolationService violationService;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();

  private UUID tenantUserId;
  private UUID tenantId;
  private UUID violationId;
  private ViolationDetailResponse detail;

  @BeforeEach
  void setUp() {
    tenantUserId = UUID.randomUUID();
    tenantId = UUID.randomUUID();
    violationId = UUID.randomUUID();

    UserPrincipal tenantPrincipal =
        UserPrincipal.create(
            User.builder()
                .id(tenantUserId)
                .email("tenant@uit.edu.vn")
                .passwordHash("hashed")
                .role(UserRole.TENANT)
                .status(UserStatus.ACTIVE)
                .build());

    TenantViolationController controller =
        new TenantViolationController(violationService, responseFactory);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(
                new PageableHandlerMethodArgumentResolver(),
                new HandlerMethodArgumentResolver() {
                  @Override
                  public boolean supportsParameter(MethodParameter parameter) {
                    return parameter.hasParameterAnnotation(AuthenticationPrincipal.class);
                  }

                  @Override
                  public Object resolveArgument(
                      MethodParameter parameter,
                      ModelAndViewContainer mavContainer,
                      NativeWebRequest webRequest,
                      WebDataBinderFactory binderFactory) {
                    return tenantPrincipal;
                  }
                })
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();

    detail =
        ViolationDetailResponse.builder()
            .id(violationId)
            .violationCode("VP-261228-0001")
            .tenantId(tenantId)
            .tenantName("Minh Tri")
            .tenantCode("KT001")
            .tenantPhone("0909090909")
            .issuedByStaffName("Nguyen Quan Ly")
            .occurredOn(LocalDate.of(2026, 12, 28))
            .violationType(ViolationType.LATE_RETURN)
            .level(ViolationLevel.FINE)
            .fineAmount(new BigDecimal("100000"))
            .note("Về sau 23h không xin phép")
            .createdAt(Instant.parse("2026-12-28T13:00:00Z"))
            .build();
  }

  @Test
  @DisplayName("GET /api/v1/tenant/violations returns paged personal violations with note")
  void getMyViolations_returnsPagedViolations() throws Exception {
    when(violationService.getTenantViolations(eq(tenantUserId), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(detail), PageRequest.of(0, 20), 1));

    mockMvc
        .perform(get("/api/v1/tenant/violations").param("page", "0").param("size", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy lịch sử vi phạm thành công"))
        .andExpect(jsonPath("$.data.items[0].id").value(violationId.toString()))
        .andExpect(jsonPath("$.data.items[0].violationCode").value("VP-261228-0001"))
        .andExpect(jsonPath("$.data.items[0].violationType").value("LATE_RETURN"))
        .andExpect(jsonPath("$.data.items[0].level").value("FINE"))
        .andExpect(jsonPath("$.data.items[0].fineAmount").value(100000))
        .andExpect(jsonPath("$.data.items[0].note").value("Về sau 23h không xin phép"))
        .andExpect(jsonPath("$.data.totalElements").value(1));

    verify(violationService).getTenantViolations(eq(tenantUserId), any(Pageable.class));
  }

  @Test
  @DisplayName("GET /api/v1/tenant/violations/{id} returns violation detail or 404")
  void getMyViolationById_returnsDetailOrNotFound() throws Exception {
    when(violationService.getTenantViolationById(tenantUserId, violationId)).thenReturn(detail);

    mockMvc
        .perform(get("/api/v1/tenant/violations/{id}", violationId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy chi tiết vi phạm thành công"))
        .andExpect(jsonPath("$.data.id").value(violationId.toString()))
        .andExpect(jsonPath("$.data.note").value("Về sau 23h không xin phép"));

    UUID otherViolationId = UUID.randomUUID();
    when(violationService.getTenantViolationById(tenantUserId, otherViolationId))
        .thenThrow(new BaseAppException(ViolationErrorCode.VIOLATION_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/tenant/violations/{id}", otherViolationId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("VIOLATION_404"));
  }

  @Test
  @DisplayName("Controller is guarded by @PreAuthorize(\"hasRole('TENANT')\")")
  void controllerHasTenantPreAuthorize() {
    PreAuthorize preAuthorize = TenantViolationController.class.getAnnotation(PreAuthorize.class);
    assertThat(preAuthorize).isNotNull();
    assertThat(preAuthorize.value()).isEqualTo("hasRole('TENANT')");
  }
}
