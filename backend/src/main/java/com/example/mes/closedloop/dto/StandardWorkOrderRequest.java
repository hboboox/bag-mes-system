package com.example.mes.closedloop.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

/**
 * 新建生产工单（带标准 6 道工艺路线）。状态固定 RELEASED、齐套标记固定 false，
 * 由调用方随后执行齐套校验（库存约束），通过后才能进入智能排产。
 *
 * @param productName 为空时取物料主数据中的成品名称
 */
public record StandardWorkOrderRequest(
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,50}") String orderNo,
    @Size(max = 100) String productName,
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,32}") String productCode,
    @NotNull @Min(1) @Max(1000000) Integer quantity,
    @NotNull @Min(1) @Max(5) Integer priority,
    @NotNull LocalDateTime dueDate) {}
