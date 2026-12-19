package com.uit.dormmanagement.dtos.response.notification;

import java.time.LocalDate;
import lombok.Builder;

@Builder
public record InvoiceReminderRunResponse(
    LocalDate asOfDate,
    int candidateCount,
    int dueSentCount,
    int overdueSentCount,
    int skippedDuplicateCount) {}
