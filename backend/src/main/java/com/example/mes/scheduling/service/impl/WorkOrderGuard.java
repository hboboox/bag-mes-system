package com.example.mes.scheduling.service.impl;

import com.example.mes.scheduling.entity.WorkOrder;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.*;
import org.springframework.stereotype.Component;

/** Called inside a caller-owned transaction. Locks serialize order and route edits. */
@Component
public class WorkOrderGuard {
  private final WorkOrderMapper orders;
  private final SchedulingTaskMapper tasks;

  public WorkOrderGuard(WorkOrderMapper orders, SchedulingTaskMapper tasks) {
    this.orders = orders;
    this.tasks = tasks;
  }

  public WorkOrder lock(Long id) {
    WorkOrder w = orders.lockById(id);
    if (w == null) throw BusinessException.notFound("工单");
    return w;
  }

  public void assertMutable(WorkOrder w) {
    if ("CANCELLED".equals(w.getStatus())) throw BusinessException.conflict("已取消工单不可修改");
    if (tasks.reservationCount(w.getId()) > 0)
      throw BusinessException.conflict("工单已被待执行任务占用，请先取消任务");
  }
}
