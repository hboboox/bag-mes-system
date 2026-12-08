
package com.example.mes.closedloop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record KittingRequest(@NotNull List<@NotNull @Valid Stock> availableStocks) {
  public record Stock(
      @NotBlank @Size(max = 32) String materialCode,
      @NotNull @PositiveOrZero BigDecimal availableQty) {}
}
