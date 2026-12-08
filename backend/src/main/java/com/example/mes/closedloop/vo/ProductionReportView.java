
package com.example.mes.closedloop.vo;

import com.example.mes.closedloop.enums.ReportAuditStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProductionReportView(
    long id, String reportNo, long workDispatchId, String dispatchNo, long workOrderId, String orderNo,
    String productName, long operationId, String operationCode, String operationName,
    long workerId, String workerCode, String workerName,
    LocalDateTime actualStartTime, LocalDateTime actualEndTime, BigDecimal actualWorkHours,
    int reportQty, int qualifiedQty, int defectQty, boolean abnormalFlag, String abnormalDesc,
    ReportAuditStatus auditStatus, String auditedBy, LocalDateTime auditedAt, String auditComment,
    LocalDateTime createdAt, LocalDateTime updatedAt) {}
