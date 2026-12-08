package com.example.mes.scheduling.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record OperationRequest(
    @NotNull @Positive Long workOrderId,
    @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_-]{0,39}") String operationCode,
    @NotBlank @Size(max = 100) String operationName,
    @NotNull @Min(1) @Max(1000) Integer sequenceNo,
    @NotNull @DecimalMin("0.001") @Digits(integer = 9, fraction = 3)
        BigDecimal standardProcessingTime,
    @Positive Long predecessorOperationId,
    @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_-]{0,39}") String requiredSkillCode) {}
