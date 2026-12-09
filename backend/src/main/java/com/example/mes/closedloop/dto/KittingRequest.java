
package com.example.mes.closedloop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * 齐套校验请求。availableStocks 为调用方提供的库存快照；省略（或请求体为空对象）时读取物料库存台账
 * mes_material_stock（2026-12-09 新增，ADR-013）。
 */
public record KittingRequest(List<@NotNull @Valid Stock> availableStocks) {
  public record Stock(
      @NotBlank @Size(max = 32) String materialCode,
      @NotNull @PositiveOrZero BigDecimal availableQty) {}
}
