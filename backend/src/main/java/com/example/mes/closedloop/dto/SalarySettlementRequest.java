
package com.example.mes.closedloop.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SalarySettlementRequest(@NotNull String settlePeriod, @Positive Long workerId) {}
