package com.uit.dormmanagement.dtos.response.portal;

import com.uit.dormmanagement.enums.ResidentStatus;
import java.util.UUID;
import lombok.Builder;

@Builder
public record TenantRoomCardResponse(
    UUID tenantId,
    String tenantCode,
    String fullName,
    ResidentStatus residentStatus,
    boolean hasActiveResidency,
    String statusMessage,
    boolean hasHistoryAccess,
    TenantActiveRoomResponse currentRoom,
    TenantDebtSummaryResponse debtSummary,
    long unreadNotificationCount) {}
