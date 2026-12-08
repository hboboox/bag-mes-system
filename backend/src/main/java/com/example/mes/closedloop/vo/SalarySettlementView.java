
package com.example.mes.closedloop.vo;

import com.example.mes.closedloop.enums.SettlementStatus;
import com.example.mes.closedloop.enums.SalaryPayMode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record SalarySettlementView(
    long id, long workerId, String workerCode, String workerName, long productionReportId, String reportNo,
    String orderNo, String operationCode, String operationName, int qualifiedQty, int defectQty,
    BigDecimal actualWorkHours, long salaryRuleId, String ruleCode, String ruleName, SalaryPayMode payMode,
    int versionNo, String settlePeriod,
    BigDecimal pieceAmount, BigDecimal timeAmount, BigDecimal deductAmount, BigDecimal totalAmount,
    SettlementStatus status, LocalDateTime createdAt, LocalDateTime updatedAt) {

  public record BatchResult(String settlePeriod, int settledCount, int skippedCount,
      List<SkippedReport> skipped, BigDecimal totalAmount) {}

  public record SkippedReport(long productionReportId, String reason) {}

  public record WorkerTotal(long workerId, long reportCount, BigDecimal pieceAmount,
      BigDecimal timeAmount, BigDecimal deductAmount, BigDecimal totalAmount) {}

  public record SearchResult(List<SalarySettlementView> details, List<WorkerTotal> workerTotals) {}
}
