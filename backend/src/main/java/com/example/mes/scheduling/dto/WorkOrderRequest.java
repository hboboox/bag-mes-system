package com.example.mes.scheduling.dto;

import com.example.mes.scheduling.enums.WorkOrderStatus;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

public record WorkOrderRequest(
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,50}") String orderNo,
    @NotBlank @Size(max = 100) String productName,
    @NotNull @Min(1) @Max(1000000) Integer quantity,
    @NotNull @Min(1) @Max(5) Integer priority,
    @NotNull LocalDateTime dueDate,
    @NotNull Boolean materialReady,
    @NotNull WorkOrderStatus status,
    @Pattern(regexp = "[A-Za-z0-9_-]{1,50}") String productCode) {

  /** 实验二/三原有 7 参数构造保持可用；productCode 为可选扩展字段（ADR-012）。 */
  public WorkOrderRequest(String orderNo, String productName, Integer quantity, Integer priority,
      LocalDateTime dueDate, Boolean materialReady, WorkOrderStatus status) {
    this(orderNo, productName, quantity, priority, dueDate, materialReady, status, null);
  }
}
