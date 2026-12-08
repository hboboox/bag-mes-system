
package com.example.mes.closedloop.dto;

import com.example.mes.closedloop.enums.ReportAuditStatus;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProductionReportRequest(
    @NotNull @Positive Long workDispatchId,
    @NotNull LocalDateTime actualStartTime,
    @NotNull LocalDateTime actualEndTime,
    @NotNull @Positive @Digits(integer = 6, fraction = 2) BigDecimal actualWorkHours,
    @NotNull @Positive @Max(1_000_000) Integer reportQty,
    @NotNull @PositiveOrZero @Max(1_000_000) Integer qualifiedQty,
    @NotNull @PositiveOrZero @Max(1_000_000) Integer defectQty,
    boolean abnormalFlag,
    @Size(max = 500) String abnormalDesc) {

  public record Audit(
      @NotNull ReportAuditStatus auditStatus,
      @NotBlank @Size(max = 100) String auditedBy,
      @Size(max = 500) String auditComment) {}
}
