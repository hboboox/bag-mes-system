
package com.example.mes.closedloop.dto;

import com.example.mes.closedloop.enums.SalaryPayMode;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SalaryRuleRequest(
    @NotBlank @Size(max = 50) String ruleCode,
    @NotBlank @Size(max = 100) String ruleName,
    @NotNull SalaryPayMode payMode,
    @Size(max = 40) String operationCode,
    @PositiveOrZero @Digits(integer = 8, fraction = 4) BigDecimal piecePrice,
    @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal hourlyRate,
    @PositiveOrZero @Digits(integer = 8, fraction = 4) BigDecimal defectDeductPrice,
    @NotNull LocalDateTime effectiveFrom) {}
