package com.uit.dormmanagement.dtos.response.report;

import java.math.BigDecimal;
import java.util.List;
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
public class OccupancyReportResponse {

  private Long totalRooms;
  private Long totalBeds;
  private Long occupiedBeds;
  private Long vacantBeds;
  private Long maintenanceBeds;
  private Double overallOccupancyRate;
  private List<FloorOccupancyItem> byFloor;
  private List<RoomTypeOccupancyItem> byRoomType;

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class FloorOccupancyItem {
    private Integer floor;
    private Long totalRooms;
    private Long totalBeds;
    private Long occupiedBeds;
    private Long vacantBeds;
    private Double occupancyRate;
  }

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class RoomTypeOccupancyItem {
    private String roomType;
    private Long totalRooms;
    private Long totalBeds;
    private Long occupiedBeds;
    private Long vacantBeds;
    private Double occupancyRate;
    private BigDecimal averagePrice;
  }
}
