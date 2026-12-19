package com.uit.dormmanagement.dtos.response.portal;

import com.uit.dormmanagement.enums.GenderPolicy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.Builder;

@Builder
public record TenantActiveRoomResponse(
    UUID roomId,
    String roomNumber,
    Integer floor,
    GenderPolicy genderPolicy,
    int totalBeds,
    int occupiedBeds,
    UUID bedId,
    String bedCode,
    UUID contractId,
    String contractCode,
    LocalDate startDate,
    LocalDate effectiveEndDate,
    long remainingDays,
    BigDecimal effectiveMonthlyRent,
    List<RoommateSummaryResponse> roommates) {}
