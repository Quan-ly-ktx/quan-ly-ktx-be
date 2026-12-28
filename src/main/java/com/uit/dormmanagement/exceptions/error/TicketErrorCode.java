package com.uit.dormmanagement.exceptions.error;

import com.uit.dormmanagement.exceptions.AppErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TicketErrorCode implements AppErrorCode {
  TICKET_NOT_FOUND("TICKET_404", "Không tìm thấy sự cố", HttpStatus.NOT_FOUND),
  TICKET_CODE_DUPLICATED("TICKET_409", "Mã sự cố đã tồn tại", HttpStatus.CONFLICT),
  TICKET_INVALID_STATUS_TRANSITION(
      "TICKET_409_STATUS", "Chuyển đổi trạng thái không hợp lệ", HttpStatus.CONFLICT),
  TICKET_DEADLINE_PASSED(
      "TICKET_400_DEADLINE", "Hạn giải quyết đã quá hạn", HttpStatus.BAD_REQUEST),
  INVALID_ASSIGNEE(
      "TICKET_400_ASSIGNEE", "Nhân viên không hợp lệ hoặc không hoạt động", HttpStatus.BAD_REQUEST),
  REPORTER_NOT_FOUND("TICKET_404_REPORTER", "Không tìm thấy người báo", HttpStatus.NOT_FOUND),
  ROOM_NOT_FOUND("TICKET_404_ROOM", "Không tìm thấy phòng", HttpStatus.NOT_FOUND),
  BED_NOT_FOUND("TICKET_404_BED", "Không tìm thấy giường", HttpStatus.NOT_FOUND),
  TENANT_ROOM_ACCESS_DENIED(
      "TICKET_403_ROOM",
      "Tenant không có quyền báo sự cố cho phòng hoặc giường này",
      HttpStatus.FORBIDDEN),
  REPORT_IMAGE_SIZE_EXCEEDED(
      "TICKET_400_IMAGE_SIZE",
      "Dung lượng ảnh báo sự cố vượt quá giới hạn cho phép (tối đa 5MB)",
      HttpStatus.BAD_REQUEST),
  UNSUPPORTED_REPORT_IMAGE_FORMAT(
      "TICKET_400_IMAGE_FORMAT",
      "Định dạng ảnh báo sự cố không được hỗ trợ (chỉ chấp nhận JPG, JPEG, PNG, WEBP)",
      HttpStatus.BAD_REQUEST),
  TICKET_IMAGE_NOT_FOUND("TICKET_404_IMAGE", "Không tìm thấy ảnh sự cố", HttpStatus.NOT_FOUND),
  IMAGE_FILE_REQUIRED(
      "TICKET_400_IMAGE_REQUIRED", "Tệp ảnh không được để trống", HttpStatus.BAD_REQUEST);

  private final String errorCode;
  private final String message;
  private final HttpStatus httpStatus;
}
