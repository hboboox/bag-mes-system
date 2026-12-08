
package com.example.mes.closedloop.vo;

import com.example.mes.closedloop.enums.SalaryPayMode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SalaryRuleView(
    long id, String ruleCode, String ruleName, SalaryPayMode payMode, String operationCode,
    BigDecimal piecePrice, BigDecimal hourlyRate, BigDecimal defectDeductPrice, int versionNo,
    boolean enabled, String activeRuleCode, LocalDateTime effectiveFrom, LocalDateTime createdAt,
    LocalDateTime updatedAt) {}
