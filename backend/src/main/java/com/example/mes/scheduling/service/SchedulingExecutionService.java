package com.example.mes.scheduling.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.example.mes.scheduling.entity.*;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.ExecutionMapper;
import com.example.mes.scheduling.mapper.SchedulingTaskMapper;
import com.example.mes.scheduling.service.DispatchPlanner.Input;
import com.example.mes.scheduling.service.DispatchPlanner.Strategy;
import java.time.LocalDate;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SchedulingExecutionService {
  private static final String VERSION = "HYBRID_EDD_SPT-1.0.0";
  private static final Logger LOG = LoggerFactory.getLogger(SchedulingExecutionService.class);
  private final SchedulingTaskMapper tasks;
  private final ExecutionMapper mapper;
  private final DispatchPlanner planner;
  private final ObjectMapper json;
  /** 物料实时复核（业务闭环模块提供，ADR-014）；实验三单独运行时为空。 */
  private final ObjectProvider<MaterialAvailabilityGuard> materialGuard;

  public SchedulingExecutionService(SchedulingTaskMapper tasks, ExecutionMapper mapper,
      DispatchPlanner planner, ObjectMapper json, ObjectProvider<MaterialAvailabilityGuard> materialGuard) {
    this.tasks = tasks;
    this.mapper = mapper;
    this.planner = planner;
    this.json = json;
    this.materialGuard = materialGuard;
  }

  public record Run(String strategy, String schedulingStatus, long computeNanos,
      List<SchedulingResultDetail> details) {}

  public record Execution(long resultId, int versionNo, String algorithmVersion,
      String taskStatus, Run result) {}

  public record Comparison(Input input, Run recommended, Run baseline) {}

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Execution execute(long taskId) {
    var task = requirePending(taskId);
    mapper.lockEquipment();
    var input = load(task);
    var run = compute(task, input, Strategy.HYBRID_EDD_SPT);
    var result = new SchedulingResult();
    result.setTaskId(taskId);
    result.setVersionNo(1);
    result.setAlgorithmVersion(VERSION);
    result.setInputSnapshot(snapshot(task, input));
    result.setSchedulingStatus(run.schedulingStatus());
    mapper.saveResult(result);
    for (int start = 0; start < run.details().size(); start += 100) {
      mapper.saveDetails(result.getId(), run.details().subList(start,
          Math.min(start + 100, run.details().size())));
    }
    if (mapper.complete(taskId) != 1) throw new IllegalStateException("Task transition failed");
    LOG.info("Executed taskId={} resultId={} algorithm={} status={} operations={}",
        taskId, result.getId(), VERSION, run.schedulingStatus(), run.details().size());
    return new Execution(result.getId(), 1, VERSION, "COMPLETED",
        new Run(run.strategy(), run.schedulingStatus(), run.computeNanos(),
            details(taskId, null, null, null, 200, 0)));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Comparison compare(long taskId) {
    var task = requirePending(taskId);
    mapper.lockEquipment();
    var input = load(task);
    return new Comparison(input, compute(task, input, Strategy.HYBRID_EDD_SPT),
        compute(task, input, Strategy.FIFO));
  }

  public List<SchedulingResultDetail> details(long taskId, Long workOrderId,
      Long equipmentId, LocalDate day, int limit, int offset) {
    if (tasks.findById(taskId) == null) throw BusinessException.notFound("排产任务");
    return mapper.details(taskId, workOrderId, equipmentId,
        day == null ? null : day.atStartOfDay(),
        day == null ? null : day.plusDays(1).atStartOfDay(), limit, offset);
  }

  private SchedulingTask requirePending(long id) {
    var task = tasks.lockById(id);
    if (task == null) throw BusinessException.notFound("排产任务");
    if (!"PENDING".equals(task.getStatus())) throw BusinessException.conflict("仅待执行任务可排产");
    return task;
  }

  private Input load(SchedulingTask task) {
    long id = task.getId();
    var orders = mapper.orders(id);
    var operations = mapper.operations(id);
    var routes = new HashMap<Long, List<Operation>>();
    operations.forEach(op -> routes.computeIfAbsent(op.getWorkOrderId(), k -> new ArrayList<>()).add(op));
    if (orders.isEmpty()) throw BusinessException.conflict("任务没有工单");
    for (var order : orders) {
      if (!"RELEASED".equals(order.getStatus()) || !Boolean.TRUE.equals(order.getMaterialReady())) {
        throw BusinessException.conflict("工单未下达或物料未齐套");
      }
      validateRoute(routes.get(order.getId()));
    }
    // 任务提交后到执行前库存可能被盘点减少：执行时再按实时库存复核（ADR-014）
    materialGuard.ifAvailable(g -> g.assertKitted(orders.stream().map(o -> o.getId()).toList()));
    var params = tasks.findParam(id);
    if (params == null) throw BusinessException.conflict("缺少策略参数");
    return new Input(orders, operations, mapper.windows(task.getPlanStartTime(), task.getPlanEndTime()),
        mapper.booked(task.getPlanStartTime().minusMinutes(params.getSetupPenaltyMinutes()),
            task.getPlanEndTime().plusMinutes(params.getSetupPenaltyMinutes())), params);
  }

  private void validateRoute(List<Operation> route) {
    if (route == null || route.isEmpty()) throw BusinessException.conflict("工单缺少工序");
    Long predecessor = null;
    int seq = 1;
    for (var op : route) {
      if (op.getSequenceNo() != seq++ || !Objects.equals(op.getPredecessorOperationId(), predecessor)) {
        throw BusinessException.conflict("工序前驱或顺序无效");
      }
      predecessor = op.getId();
    }
  }

  private Run compute(SchedulingTask task, Input input, Strategy strategy) {
    long start = System.nanoTime();
    var rows = planner.plan(input, task.getPlanStartTime(), strategy);
    long nanos = System.nanoTime() - start;
    boolean feasible = rows.stream().allMatch(r -> "SCHEDULED".equals(r.getSchedulingStatus()));
    return new Run(strategy.name(), feasible ? "FEASIBLE" : "INFEASIBLE", nanos, rows);
  }

  private String snapshot(SchedulingTask task, Input input) {
    try {
      return json.writeValueAsString(Map.of("taskId", task.getId(),
          "planStartTime", task.getPlanStartTime(), "planEndTime", task.getPlanEndTime(), "input", input));
    } catch (JacksonException e) {
      throw new IllegalStateException("无法序列化排产输入", e);
    }
  }
}
