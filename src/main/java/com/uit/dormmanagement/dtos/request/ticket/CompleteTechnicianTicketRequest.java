package com.uit.dormmanagement.dtos.request.ticket;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
public class CompleteTechnicianTicketRequest {

  @JsonAlias("resolutionNote")
  @NotBlank(message = "Ghi chú xử lý là bắt buộc")
  @Size(max = 5000, message = "Ghi chú xử lý không được vượt quá 5000 ký tự")
  private String resolutionNotes;

  private String resolutionImageFileKey;

  private List<@Valid ReplacementPartInput> parts;

  @Getter
  @Setter
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class ReplacementPartInput {
    @NotBlank(message = "Tên vật tư là bắt buộc")
    private String name;

    @Min(value = 1, message = "Số lượng vật tư tối thiểu là 1")
    private int quantity;

    @NotNull(message = "Đơn giá vật tư là bắt buộc")
    @DecimalMin(value = "0", message = "Đơn giá vật tư không được âm")
    private BigDecimal unitPrice;
  }
}
