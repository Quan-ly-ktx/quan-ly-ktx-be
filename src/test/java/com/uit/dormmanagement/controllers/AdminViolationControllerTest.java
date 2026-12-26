package com.uit.dormmanagement.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.uit.dormmanagement.dtos.request.violation.CreateViolationRequest;
import com.uit.dormmanagement.dtos.request.violation.UpdateViolationRequest;
import com.uit.dormmanagement.dtos.response.ResponseFactory;
import com.uit.dormmanagement.dtos.response.violation.ViolationDetailResponse;
import com.uit.dormmanagement.dtos.response.violation.ViolationSummaryResponse;
import com.uit.dormmanagement.enums.ViolationLevel;
import com.uit.dormmanagement.enums.ViolationType;
import com.uit.dormmanagement.exceptions.AppExceptionHandler;
import com.uit.dormmanagement.exceptions.BaseAppException;
import com.uit.dormmanagement.exceptions.error.ViolationErrorCode;
import com.uit.dormmanagement.services.ViolationService;
import java.lang.reflect.Method;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class AdminViolationControllerTest {

  @Mock private ViolationService violationService;

  private MockMvc mockMvc;
  private final ResponseFactory responseFactory = new ResponseFactory();

  private UUID violationId;
  private UUID tenantId;
  private UUID staffId;
  private ViolationSummaryResponse summary;
  private ViolationDetailResponse detail;

  @BeforeEach
  void setUp() {
    AdminViolationController controller =
        new AdminViolationController(violationService, responseFactory);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .setControllerAdvice(new AppExceptionHandler(responseFactory))
            .build();

    violationId = UUID.randomUUID();
    tenantId = UUID.randomUUID();
    staffId = UUID.randomUUID();

    summary =
        ViolationSummaryResponse.builder()
            .id(violationId)
            .violationCode("VP-261226-0001")
            .tenantName("Le Thi B")
            .tenantCode("KT001")
            .tenantPhone("0902345678")
            .issuedByStaffName("Nguyen Quan Ly")
            .occurredOn(LocalDate.of(2026, 12, 26))
            .violationType(ViolationType.NOISE)
            .level(ViolationLevel.FINE)
            .fineAmount(new BigDecimal("100000"))
            .createdAt(Instant.parse("2026-12-26T02:00:00Z"))
            .build();

    detail =
        ViolationDetailResponse.builder()
            .id(violationId)
            .violationCode("VP-261226-0001")
            .tenantId(tenantId)
            .tenantName("Le Thi B")
            .tenantCode("KT001")
            .tenantPhone("0902345678")
            .tenantIdCard("079204009999")
            .issuedByStaffId(staffId)
            .issuedByStaffName("Nguyen Quan Ly")
            .issuedByStaffPhone("0909111222")
            .occurredOn(LocalDate.of(2026, 12, 26))
            .violationType(ViolationType.NOISE)
            .level(ViolationLevel.FINE)
            .fineAmount(new BigDecimal("100000"))
            .note("Gây ồn sau 23h")
            .createdAt(Instant.parse("2026-12-26T02:00:00Z"))
            .build();
  }

  @Test
  @DisplayName("GET /api/v1/admin/violations: returns paginated violations with filters")
  void getViolations_returnsPaginatedList() throws Exception {
    LocalDate from = LocalDate.of(2026, 12, 1);
    LocalDate to = LocalDate.of(2026, 12, 31);
    when(violationService.getViolations(
            any(Pageable.class),
            eq(tenantId),
            eq(ViolationType.NOISE),
            eq(ViolationLevel.FINE),
            eq(from),
            eq(to),
            eq("KT001")))
        .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 10), 1));

    mockMvc
        .perform(
            get("/api/v1/admin/violations")
                .param("page", "0")
                .param("size", "10")
                .param("tenantId", tenantId.toString())
                .param("violationType", "NOISE")
                .param("level", "FINE")
                .param("fromDate", "2026-12-01")
                .param("toDate", "2026-12-31")
                .param("search", "KT001"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Lấy danh sách vi phạm thành công"))
        .andExpect(jsonPath("$.data.items[0].violationCode").value("VP-261226-0001"))
        .andExpect(jsonPath("$.data.totalElements").value(1));
  }

  @Test
  @DisplayName("GET /api/v1/admin/violations/{id}: returns detail and maps 404 VIOLATION_404")
  void getViolationById_returnsDetailAndHandlesNotFound() throws Exception {
    when(violationService.getViolationById(violationId)).thenReturn(detail);

    mockMvc
        .perform(get("/api/v1/admin/violations/{id}", violationId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Lấy chi tiết vi phạm thành công"))
        .andExpect(jsonPath("$.data.id").value(violationId.toString()))
        .andExpect(jsonPath("$.data.fineAmount").value(100000));

    UUID missingId = UUID.randomUUID();
    when(violationService.getViolationById(missingId))
        .thenThrow(new BaseAppException(ViolationErrorCode.VIOLATION_NOT_FOUND));

    mockMvc
        .perform(get("/api/v1/admin/violations/{id}", missingId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("VIOLATION_404"));
  }

  @Test
  @DisplayName("POST /api/v1/admin/violations: creates with 201, validates payload, and maps 404")
  void createViolation_createsValidatesAndHandlesErrors() throws Exception {
    when(violationService.createViolation(any(CreateViolationRequest.class))).thenReturn(detail);

    String validBody =
        """
        {
          "tenantId": "%s",
          "issuedByStaffId": "%s",
          "occurredOn": "2026-12-26",
          "violationType": "NOISE",
          "level": "FINE",
          "fineAmount": 100000,
          "note": "Gây ồn sau 23h"
        }
        """
            .formatted(tenantId, staffId);

    mockMvc
        .perform(
            post("/api/v1/admin/violations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.httpStatus").value(201))
        .andExpect(jsonPath("$.message").value("Tạo biên bản vi phạm thành công"))
        .andExpect(jsonPath("$.data.violationCode").value("VP-261226-0001"));

    mockMvc
        .perform(
            post("/api/v1/admin/violations").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items.tenantId").exists())
        .andExpect(jsonPath("$.items.issuedByStaffId").exists())
        .andExpect(jsonPath("$.items.occurredOn").exists())
        .andExpect(jsonPath("$.items.violationType").exists())
        .andExpect(jsonPath("$.items.level").exists());

    when(violationService.createViolation(any(CreateViolationRequest.class)))
        .thenThrow(new BaseAppException(ViolationErrorCode.TENANT_NOT_FOUND));

    mockMvc
        .perform(
            post("/api/v1/admin/violations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("VIOLATION_404_TENANT"));
  }

  @Test
  @DisplayName(
      "PUT /api/v1/admin/violations/{id}: updates violation, validates note length, and maps 404")
  void updateViolation_updatesValidatesAndHandlesNotFound() throws Exception {
    when(violationService.updateViolation(eq(violationId), any(UpdateViolationRequest.class)))
        .thenReturn(detail);

    mockMvc
        .perform(
            put("/api/v1/admin/violations/{id}", violationId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"Ghi chú cập nhật\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message").value("Cập nhật vi phạm thành công"));

    String tooLongNote = "x".repeat(5001);
    mockMvc
        .perform(
            put("/api/v1/admin/violations/{id}", violationId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"" + tooLongNote + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("WEB_400_VAL"))
        .andExpect(jsonPath("$.items.note").exists());

    UUID missingId = UUID.randomUUID();
    when(violationService.updateViolation(eq(missingId), any(UpdateViolationRequest.class)))
        .thenThrow(new BaseAppException(ViolationErrorCode.VIOLATION_NOT_FOUND));

    mockMvc
        .perform(
            put("/api/v1/admin/violations/{id}", missingId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"Ghi chú\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("VIOLATION_404"));
  }

  @Test
  @DisplayName("DELETE /api/v1/admin/violations/{id}: deletes with SuccessResponse and maps 404")
  void deleteViolation_deletesAndHandlesNotFound() throws Exception {
    doNothing().when(violationService).deleteViolation(violationId);

    mockMvc
        .perform(delete("/api/v1/admin/violations/{id}", violationId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.httpStatus").value(200))
        .andExpect(jsonPath("$.message").value("Xóa vi phạm thành công"));

    verify(violationService).deleteViolation(violationId);

    UUID missingId = UUID.randomUUID();
    doThrow(new BaseAppException(ViolationErrorCode.VIOLATION_NOT_FOUND))
        .when(violationService)
        .deleteViolation(missingId);

    mockMvc
        .perform(delete("/api/v1/admin/violations/{id}", missingId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("VIOLATION_404"));
  }

  @Test
  @DisplayName("All AdminViolationController endpoints enforce MANAGER role via @PreAuthorize")
  void allEndpoints_requireManagerRole() throws Exception {
    List<Method> endpoints =
        List.of(
            AdminViolationController.class.getMethod(
                "getViolations",
                Pageable.class,
                UUID.class,
                ViolationType.class,
                ViolationLevel.class,
                LocalDate.class,
                LocalDate.class,
                String.class),
            AdminViolationController.class.getMethod("getViolationById", UUID.class),
            AdminViolationController.class.getMethod(
                "createViolation", CreateViolationRequest.class),
            AdminViolationController.class.getMethod(
                "updateViolation", UUID.class, UpdateViolationRequest.class),
            AdminViolationController.class.getMethod("deleteViolation", UUID.class));

    for (Method method : endpoints) {
      PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
      assertThat(annotation).as("Missing @PreAuthorize on %s", method.getName()).isNotNull();
      assertThat(annotation.value()).isEqualTo("hasRole('MANAGER')");
    }

    verifyNoInteractions(violationService);
  }
}
