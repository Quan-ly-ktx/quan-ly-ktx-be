package com.uit.dormmanagement.exceptions.error;

import com.uit.dormmanagement.exceptions.AppErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ViolationErrorCode implements AppErrorCode {
  VIOLATION_NOT_FOUND("VIOLATION_404", "Không tìm thấy biên bản vi phạm", HttpStatus.NOT_FOUND),
  VIOLATION_CODE_DUPLICATED("VIOLATION_409", "Mã vi phạm đã tồn tại", HttpStatus.CONFLICT),
  TENANT_NOT_FOUND("VIOLATION_404_TENANT", "Không tìm thấy khách thuê", HttpStatus.NOT_FOUND),
  STAFF_NOT_FOUND(
      "VIOLATION_404_STAFF", "Không tìm thấy nhân viên lập biên bản", HttpStatus.NOT_FOUND),
  INVALID_VIOLATION_LEVEL(
      "VIOLATION_400_LEVEL", "Mức độ vi phạm không hợp lệ", HttpStatus.BAD_REQUEST),
  VIOLATION_HAS_PAYMENT(
      "VIOLATION_409_PAYMENT",
      "Vi phạm đã có thanh toán liên quan, không thể xóa",
      HttpStatus.CONFLICT);

  private final String errorCode;
  private final String message;
  private final HttpStatus httpStatus;
}
