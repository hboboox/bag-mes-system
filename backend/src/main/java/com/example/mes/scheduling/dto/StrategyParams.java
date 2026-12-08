package com.example.mes.scheduling.dto;

import jakarta.validation.constraints.*;

public record StrategyParams(
    @NotNull @AssertTrue Boolean priorityFirst,
    @NotNull @Min(0) @Max(0) Integer dueDateToleranceMinutes,
    @NotNull @Min(0) @Max(480) Integer setupPenaltyMinutes,
    @NotNull Boolean balanceLoad,
    @NotNull Boolean minimizeIdle) {}
