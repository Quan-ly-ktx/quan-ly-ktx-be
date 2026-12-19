package com.uit.dormmanagement.services;

import com.uit.dormmanagement.dtos.response.portal.TenantRoomCardResponse;
import java.util.UUID;

public interface TenantPortalService {

  TenantRoomCardResponse getRoomCard(UUID tenantUserId);
}
