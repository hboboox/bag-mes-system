
package com.example.mes.closedloop.service;

import com.example.mes.closedloop.dto.ProductionReportRequest;
import com.example.mes.closedloop.enums.DispatchStatus;
import com.example.mes.closedloop.enums.ReportAuditStatus;
import com.example.mes.closedloop.mapper.DispatchMapper;
import com.example.mes.closedloop.mapper.ProductionReportMapper;
import com.example.mes.closedloop.mapper.ProductionReportMapper.Dispatch;
import com.example.mes.closedloop.vo.ProductionReportView;
import com.example.mes.scheduling.exception.BusinessException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductionReportService {
  private static final ZoneId SHOP_TIME = ZoneId.of("Asia/Shanghai");
  private final ProductionReportMapper reports;
  private final DispatchMapper dispatches;

  public ProductionReportService(ProductionReportMapper reports, DispatchMapper dispatches) {
    this.reports = reports;
    this.dispatches = dispatches;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ProductionReportView submit(ProductionReportRequest request) {
    validate(request);
    Dispatch dispatch = lockDispatch(request.workDispatchId());
    if (!isReportable(dispatch.status())) {
      throw new BusinessException(409, "DISPATCH_NOT_REPORTABLE", "只有已下发或生产中的派工单可以报工");
    }
    if (reports.countIncompletePredecessors(dispatch.id()) > 0) {
      throw BusinessException.conflict("前道工序尚未完工");
    }
    if (reports.submittedQuantity(dispatch.id()) + request.reportQty() > dispatch.dispatchQty()) {
      throw new BusinessException(409, "REPORT_QTY_EXCEEDED", "待审核与已通过的累计报工数量不得超过派工数量");
    }
    String reportNo = "PR-" + UUID.randomUUID();
    reports.insert(reportNo, dispatch, request);
    if (dispatch.status() == DispatchStatus.DISPATCHED) {
      dispatches.changeStatus(dispatch.id(), DispatchStatus.DISPATCHED.name(), DispatchStatus.IN_PROGRESS.name(), null);
    }
    return reports.findByNumber(reportNo);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ProductionReportView audit(long id, ProductionReportRequest.Audit request) {
    if (request.auditStatus() == ReportAuditStatus.PENDING) {
      throw validation("审核结果必须是 APPROVED 或 REJECTED");
    }
    if (request.auditStatus() == ReportAuditStatus.REJECTED
        && (request.auditComment() == null || request.auditComment().isBlank())) {
      throw validation("驳回报工必须填写审核意见");
    }
    Long dispatchId = reports.findDispatchId(id);
    if (dispatchId == null) {
      throw BusinessException.notFound("报工单");
    }
    // 提交、审核和派工状态变更都以同一派工行为锁，串行核对数量和状态。
    Dispatch dispatch = lockDispatch(dispatchId);
    boolean approved = request.auditStatus() == ReportAuditStatus.APPROVED;
    if (approved && !isReportable(dispatch.status()) && dispatch.status() != DispatchStatus.COMPLETED) {
      throw BusinessException.conflict("派工状态不允许审核通过");
    }
    if (reports.audit(id, request, LocalDateTime.now(SHOP_TIME).truncatedTo(ChronoUnit.MILLIS)) != 1) {
      throw new BusinessException(409, "REPORT_ALREADY_AUDITED", "只有待审核的报工单可以审核");
    }
    if (approved && isReportable(dispatch.status())
        && reports.approvedQualifiedQuantity(dispatchId) >= dispatch.dispatchQty()) {
      dispatches.changeStatus(dispatchId, dispatch.status().name(), DispatchStatus.COMPLETED.name(), null);
    }
    return reports.findById(id);
  }

  public ProductionReportView get(long id) {
    ProductionReportView report = reports.findById(id);
    if (report == null) {
      throw BusinessException.notFound("报工单");
    }
    return report;
  }

  public List<ProductionReportView> list(Long workOrderId, Long workDispatchId, Long workerId, ReportAuditStatus auditStatus,
      Boolean abnormalFlag, int limit, int offset) {
    return reports.list(workOrderId, workDispatchId, workerId, auditStatus, abnormalFlag, limit, offset);
  }

  private Dispatch lockDispatch(long id) {
    Dispatch dispatch = reports.lockDispatch(id);
    if (dispatch == null) {
      throw BusinessException.notFound("派工单");
    }
    return dispatch;
  }

  private static boolean isReportable(DispatchStatus status) {
    return status == DispatchStatus.DISPATCHED || status == DispatchStatus.IN_PROGRESS;
  }

  private static BusinessException validation(String message) {
    return new BusinessException(400, "VALIDATION_ERROR", message);
  }

  private static void validate(ProductionReportRequest request) {
    if (request.qualifiedQty() + request.defectQty() != request.reportQty()) {
      throw validation("合格数与次品数之和必须等于报工总数");
    }
    LocalDateTime start = request.actualStartTime();
    LocalDateTime end = request.actualEndTime();
    if (start.getYear() < 1000 || end.getYear() > 9999
        || start.getNano() % 1_000_000 != 0 || end.getNano() % 1_000_000 != 0 || !end.isAfter(start)) {
      throw validation("实际完工时间必须晚于开工时间，时间精度最多为毫秒");
    }
    if (request.abnormalFlag() && (request.abnormalDesc() == null || request.abnormalDesc().isBlank())) {
      throw validation("标记异常时必须填写异常说明");
    }
  }
}
