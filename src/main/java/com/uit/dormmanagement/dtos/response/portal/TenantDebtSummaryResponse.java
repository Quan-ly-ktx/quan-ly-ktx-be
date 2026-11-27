package com.uit.dormmanagement.dtos.response.portal;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Builder;

@Builder
public record TenantDebtSummaryResponse(
    long debtInvoiceCount,
    BigDecimal debtAmount,
    long overdueInvoiceCount,
    BigDecimal overdueAmount,
    long pendingConfirmationCount,
    BigDecimal pendingConfirmationAmount,
    LocalDate nearestDueDate) {}
