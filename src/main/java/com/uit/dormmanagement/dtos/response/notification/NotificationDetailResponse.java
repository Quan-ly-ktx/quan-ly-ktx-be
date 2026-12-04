package com.uit.dormmanagement.dtos.response.notification;

import com.uit.dormmanagement.enums.NotificationEventType;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDetailResponse {

  private UUID id;
  private NotificationEventType eventType;
  private String title;
  private String body;
  private boolean read;
  private Instant readAt;
  private Instant createdAt;
}
