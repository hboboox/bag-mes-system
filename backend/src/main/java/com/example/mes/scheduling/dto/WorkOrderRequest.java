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
    @NotNull WorkOrderStatus status) {}
