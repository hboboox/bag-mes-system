package com.example.mes.scheduling.service.impl;

import com.example.mes.scheduling.dto.WorkOrderRequest;
import com.example.mes.scheduling.entity.WorkOrder;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.*;
import com.example.mes.scheduling.service.WorkOrderService;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkOrderServiceImpl implements WorkOrderService {
  private final WorkOrderMapper mapper;
  private final OperationMapper operations;
  private final SchedulingTaskMapper tasks;
  private final WorkOrderGuard guard;

  public WorkOrderServiceImpl(
      WorkOrderMapper mapper,
      OperationMapper operations,
      SchedulingTaskMapper tasks,
      WorkOrderGuard guard) {
    this.mapper = mapper;
    this.operations = operations;
    this.tasks = tasks;
    this.guard = guard;
  }

  private WorkOrder apply(WorkOrder w, WorkOrderRequest r) {
    if (r.dueDate().getNano() % 1000000 != 0) throw BusinessException.invalid("交期最多支持毫秒精度");
    w.setOrderNo(r.orderNo().toUpperCase(Locale.ROOT));
    w.setProductName(r.productName().trim());
    w.setProductCode(r.productCode() == null ? null : r.productCode().toUpperCase(Locale.ROOT));
    w.setQuantity(r.quantity());
    w.setPriority(r.priority());
    w.setDueDate(r.dueDate());
    w.setMaterialReady(r.materialReady());
    w.setStatus(r.status().name());
    return w;
  }

  @Override
  @Transactional
  public WorkOrder create(WorkOrderRequest r) {
    if (r.status().name().equals("CANCELLED"))
      throw BusinessException.conflict("新建工单只能为DRAFT或RELEASED");
    WorkOrder w = apply(new WorkOrder(), r);
    mapper.insert(w);
    return get(w.getId());
  }

  @Override
  public WorkOrder get(Long id) {
    WorkOrder w = mapper.findById(id);
    if (w == null) throw BusinessException.notFound("工单");
    return w.evaluateSchedulability();
  }

  @Override
  public List<WorkOrder> list(int limit, int offset) {
    return mapper.findAll(limit, offset).stream().map(WorkOrder::evaluateSchedulability).toList();
  }

  @Override
  @Transactional
  public WorkOrder update(Long id, WorkOrderRequest r) {
    WorkOrder w = guard.lock(id);
    guard.assertMutable(w);
    if ("RELEASED".equals(w.getStatus()) && r.status().name().equals("DRAFT"))
      throw BusinessException.conflict("非法状态转换：RELEASED不能退回DRAFT");
    mapper.update(apply(w, r));
    return get(id);
  }

  @Override
  @Transactional
  public void delete(Long id) {
    WorkOrder w = guard.lock(id);
    if (tasks.reservationCount(id) > 0
        || tasks.historyCount(id) > 0
        || !operations.findByWorkOrderId(id).isEmpty())
      throw BusinessException.conflict("工单存在工序、任务或历史引用，禁止删除");
    mapper.delete(w.getId());
  }
}
