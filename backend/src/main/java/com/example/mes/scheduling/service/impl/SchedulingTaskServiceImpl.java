package com.example.mes.scheduling.service.impl;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.example.mes.scheduling.dto.*;
import com.example.mes.scheduling.entity.*;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.*;
import com.example.mes.scheduling.service.MaterialAvailabilityGuard;
import com.example.mes.scheduling.service.SchedulingTaskService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import org.slf4j.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SchedulingTaskServiceImpl implements SchedulingTaskService {
  private static final Logger log = LoggerFactory.getLogger(SchedulingTaskServiceImpl.class);
  private final SchedulingTaskMapper tasks;
  private final WorkOrderMapper orders;
  private final OperationMapper operations;
  private final ResourceMapper resources;
  private final WorkOrderGuard guard;
  private final ObjectMapper json;
  /** 物料实时复核（业务闭环模块提供，ADR-014）；实验三单独运行时为空。 */
  private final ObjectProvider<MaterialAvailabilityGuard> materialGuard;

  public SchedulingTaskServiceImpl(
      SchedulingTaskMapper tasks,
      WorkOrderMapper orders,
      OperationMapper operations,
      ResourceMapper resources,
      WorkOrderGuard guard,
      ObjectMapper json,
      ObjectProvider<MaterialAvailabilityGuard> materialGuard) {
    this.tasks = tasks;
    this.orders = orders;
    this.operations = operations;
    this.resources = resources;
    this.guard = guard;
    this.json = json;
    this.materialGuard = materialGuard;
  }

  private String encode(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JacksonException e) {
      throw new IllegalStateException("JSON serialization failed", e);
    }
  }

  private Object decode(String value) {
    try {
      return json.readTree(value);
    } catch (JacksonException e) {
      throw new IllegalStateException("Stored JSON invalid", e);
    }
  }

  private String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private SchedulingTask require(Long id) {
    SchedulingTask t = tasks.findById(id);
    if (t == null) throw BusinessException.notFound("排产任务");
    return t;
  }

  private void requireMillisecondPrecision(java.time.LocalDateTime time) {
    if (time != null && time.getNano() % 1000000 != 0)
      throw BusinessException.invalid("时间最多支持毫秒精度");
  }

  private Map<String, Object> view(SchedulingTask t) {
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("id", t.getId());
    v.put("taskNo", t.getTaskNo());
    v.put("requestKey", t.getRequestKey());
    v.put("strategyType", t.getStrategyType());
    v.put("status", t.getStatus());
    v.put("algorithmExecuted", "COMPLETED".equals(t.getStatus()));
    v.put("planStartTime", t.getPlanStartTime());
    v.put("planEndTime", t.getPlanEndTime());
    v.put("strategyParams", decode(t.getParamSnapshot()));
    v.put("selection", decode(t.getSelectionSnapshot()));
    v.put("remark", t.getRemark());
    v.put("createdAt", t.getCreatedAt());
    v.put("updatedAt", t.getUpdatedAt());
    v.put("workOrderIds", tasks.workOrderIds(t.getId()));
    return v;
  }

  @Override
  @Transactional
  public Map<String, Object> submit(String requestKey, SchedulingTaskRequest r) {
    List<Long> ids = r.workOrderIds().stream().sorted().toList();
    requireMillisecondPrecision(r.planStartTime());
    requireMillisecondPrecision(r.planEndTime());
    requireMillisecondPrecision(r.dueDateFrom());
    requireMillisecondPrecision(r.dueDateTo());
    if (new HashSet<>(ids).size() != ids.size()) throw BusinessException.invalid("工单ID不能重复");
    if (!r.planEndTime().isAfter(r.planStartTime()))
      throw BusinessException.invalid("计划结束时间必须晚于开始时间");
    if (r.priorityMin() != null && r.priorityMax() != null && r.priorityMin() > r.priorityMax())
      throw BusinessException.invalid("优先级范围倒置");
    if (r.dueDateFrom() != null && r.dueDateTo() != null && r.dueDateFrom().isAfter(r.dueDateTo()))
      throw BusinessException.invalid("交期范围倒置");
    if (!"HYBRID_EDD_SPT".equals(r.strategyType()))
      throw BusinessException.invalid("只支持实验一HYBRID_EDD_SPT");
    for (Long id : ids) {
      WorkOrder w = guard.lock(id);
      if (!"RELEASED".equals(w.getStatus()))
        throw BusinessException.conflict("工单" + id + "未下达或已取消");
      if (!Boolean.TRUE.equals(w.getMaterialReady()))
        throw BusinessException.conflict("工单" + id + "物料未齐套");
      if (r.priorityMin() != null && w.getPriority() < r.priorityMin()
          || r.priorityMax() != null && w.getPriority() > r.priorityMax())
        throw BusinessException.invalid("工单不满足优先级条件");
      if (r.dueDateFrom() != null && w.getDueDate().isBefore(r.dueDateFrom())
          || r.dueDateTo() != null && w.getDueDate().isAfter(r.dueDateTo()))
        throw BusinessException.invalid("工单不满足交期条件");
      List<Operation> route = operations.findByWorkOrderId(id);
      if (route.isEmpty()) throw BusinessException.conflict("工单" + id + "缺少工序");
      Long predecessor = null;
      int seq = 1;
      for (Operation o : route) {
        if (o.getSequenceNo() != seq++
            || !Objects.equals(predecessor, o.getPredecessorOperationId()))
          throw BusinessException.conflict("工单工序链不完整");
        predecessor = o.getId();
      }
      if (tasks.reservationCount(id) > 0) throw BusinessException.conflict("工单" + id + "已被待执行任务占用");
    }
    // 齐套标记只是上次校验的结果；提交时按当前库存台账再复核一次（ADR-014）
    materialGuard.ifAvailable(g -> g.assertKitted(ids));
    Map<String, Object> selection = new LinkedHashMap<>();
    selection.put("workOrderIds", ids);
    selection.put("priorityMin", r.priorityMin());
    selection.put("priorityMax", r.priorityMax());
    selection.put("dueDateFrom", r.dueDateFrom());
    selection.put("dueDateTo", r.dueDateTo());
    String params = encode(r.strategyParams());
    Map<String, Object> fingerprint = new LinkedHashMap<>(selection);
    fingerprint.put("planStartTime", r.planStartTime());
    fingerprint.put("planEndTime", r.planEndTime());
    fingerprint.put("strategyType", r.strategyType());
    fingerprint.put("strategyParams", r.strategyParams());
    SchedulingTask t = new SchedulingTask();
    t.setTaskNo("TASK-" + UUID.randomUUID());
    t.setRequestKey(requestKey);
    t.setActiveFingerprint(hash(encode(fingerprint)));
    t.setStrategyType(r.strategyType());
    t.setParamSnapshot(params);
    t.setSelectionSnapshot(encode(selection));
    t.setStatus("PENDING");
    t.setPlanStartTime(r.planStartTime());
    t.setPlanEndTime(r.planEndTime());
    t.setRemark(r.remark());
    tasks.insert(t);
    StrategyParams p = r.strategyParams();
    SchedulingStrategyParam saved = new SchedulingStrategyParam();
    saved.setTaskId(t.getId());
    saved.setPriorityFirst(p.priorityFirst());
    saved.setDueDateToleranceMinutes(p.dueDateToleranceMinutes());
    saved.setSetupPenaltyMinutes(p.setupPenaltyMinutes());
    saved.setBalanceLoad(p.balanceLoad());
    saved.setMinimizeIdle(p.minimizeIdle());
    tasks.insertParam(saved);
    for (Long id : ids) {
      tasks.insertWorkOrder(t.getId(), id);
      tasks.reserve(t.getId(), id);
    }
    log.info(
        "Task persisted id={} status=PENDING orderCount={}; algorithm not executed",
        t.getId(),
        ids.size());
    return get(t.getId());
  }

  @Override
  @Transactional(readOnly = true)
  public Map<String, Object> get(Long id) {
    return view(require(id));
  }

  @Override
  @Transactional(readOnly = true)
  public List<Map<String, Object>> list(int limit, int offset) {
    return tasks.findAll(limit, offset).stream().map(this::view).toList();
  }

  @Override
  @Transactional
  public Map<String, Object> changeStatus(Long id, String target) {
    SchedulingTask t = tasks.lockById(id);
    if (t == null) throw BusinessException.notFound("排产任务");
    if (!"CANCELLED".equals(target) || !"PENDING".equals(t.getStatus()))
      throw BusinessException.conflict("仅支持PENDING转CANCELLED，实验二不可执行算法");
    tasks.cancel(id);
    tasks.releaseReservations(id);
    log.info("Task cancelled id={}", id);
    return get(id);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<String, Object> inputs(Long id) {
    Map<String, Object> input = new LinkedHashMap<>();
    input.put("task", get(id));
    List<Long> ids = tasks.workOrderIds(id);
    input.put("workOrders", ids.stream().map(orders::findById).toList());
    input.put(
        "operations", ids.stream().flatMap(x -> operations.findByWorkOrderId(x).stream()).toList());
    input.put("strategyParameters", tasks.findParam(id));
    input.put("equipment", resources.equipment());
    input.put("capabilities", resources.capabilities());
    input.put("shifts", resources.shifts());
    input.put("equipmentShifts", resources.equipmentShifts());
    input.put("workers", resources.workers());
    input.put("workerSkills", resources.workerSkills());
    input.put("workerShifts", resources.workerShifts());
    input.put("resourceDataMode", "CURRENT_MASTER_DATA_REVALIDATE_IN_EXPERIMENT_03");
    return input;
  }
}
