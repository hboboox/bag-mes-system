package com.example.mes.closedloop.vo;

import com.example.mes.scheduling.entity.WorkOrder;
import java.math.BigDecimal;
import java.util.List;

public final class WorkOrderRouting {
  private WorkOrderRouting() {}

  /** 工单 + 工艺路线（工序按 sequenceNo 升序，串行：每道工序的前驱是上一道）。 */
  public record Routing(WorkOrder workOrder, List<Step> steps) {}

  /**
   * @param batchMinutes 整批标准工时（operation.standard_processing_time，分钟）
   * @param unitMinutes 单件标准工时 = 整批 / 工单数量（3 位小数）
   * @param status NOT_SCHEDULED 未排产 / SCHEDULED 已排产未发布 / 派工单状态（DISPATCHED、IN_PROGRESS、COMPLETED、CANCELLED…）
   */
  public record Step(
      long id,
      int sequenceNo,
      String operationCode,
      String operationName,
      BigDecimal batchMinutes,
      BigDecimal unitMinutes,
      Long predecessorOperationId,
      String predecessorName,
      String requiredSkillCode,
      String status,
      String dispatchNo) {}
}
