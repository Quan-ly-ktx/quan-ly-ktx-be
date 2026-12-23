package com.uit.dormmanagement.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ReportType {
  DASHBOARD("Tổng quan"),
  OCCUPANCY("Tỷ lệ lấp đầy"),
  REVENUE("Doanh thu"),
  VIOLATIONS("Vi phạm"),
  TICKETS("Sự cố"),
  TENANTS("Khách thuê");

  private final String displayName;
}
