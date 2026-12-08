package com.example.mes.scheduling.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

public record SchedulingTaskRequest(
    @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> workOrderIds,
    @Min(1) @Max(5) Integer priorityMin,
    @Min(1) @Max(5) Integer priorityMax,
    LocalDateTime dueDateFrom,
    LocalDateTime dueDateTo,
    @NotNull LocalDateTime planStartTime,
    @NotNull LocalDateTime planEndTime,
    @NotBlank @Pattern(regexp = "HYBRID_EDD_SPT") String strategyType,
    @NotNull @Valid StrategyParams strategyParams,
    @Size(max = 500) String remark) {}
