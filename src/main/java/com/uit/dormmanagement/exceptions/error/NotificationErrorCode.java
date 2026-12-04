package com.uit.dormmanagement.exceptions.error;

import com.uit.dormmanagement.exceptions.AppErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum NotificationErrorCode implements AppErrorCode {
  NOTIFICATION_NOT_FOUND("NOTIF_404", "Không tìm thấy thông báo", HttpStatus.NOT_FOUND),
  NOTIFICATION_ALREADY_READ("NOTIF_409_READ", "Thông báo đã được đọc", HttpStatus.CONFLICT);

  private final String errorCode;
  private final String message;
  private final HttpStatus httpStatus;
}
