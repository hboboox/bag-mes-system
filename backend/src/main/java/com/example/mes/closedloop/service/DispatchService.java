package com.example.mes.closedloop.service;

import com.example.mes.closedloop.dto.DispatchQuery;
import com.example.mes.closedloop.dto.DispatchStatusRequest;
import com.example.mes.closedloop.enums.DispatchStatus;
import com.example.mes.closedloop.mapper.DispatchMapper;
import com.example.mes.closedloop.vo.DispatchView;
import com.example.mes.closedloop.vo.PublishResult;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.SchedulingTaskMapper;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 排产结果发布与车间派工。
 *
 * <p>发布幂等：结果行加锁 + 条件更新 FEASIBLE→PUBLISHED，第二次发布看到的状态已是 PUBLISHED，直接拦截；
 * 数据库层 work_dispatch.uk_dispatch_detail 再保证一条排产明细最多一张派工单。
 */
@Service
public class DispatchService {
  private static final Logger LOG = LoggerFactory.getLogger(DispatchService.class);
  private final DispatchMapper mapper;
  private final SchedulingTaskMapper tasks;

  public DispatchService(DispatchMapper mapper, SchedulingTaskMapper tasks) {
    this.mapper = mapper;
    this.tasks = tasks;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public PublishResult publish(long taskId) {
    if (tasks.lockById(taskId) == null) throw BusinessException.notFound("排产任务");
    Map<String, Object> result = mapper.lockLatestResult(taskId);
    if (result == null) {
      throw new BusinessException(409, "RESULT_NOT_FOUND", "该任务尚未执行排产，没有可发布的结果");
    }
    long resultId = number(result, "id");
    String status = String.valueOf(value(result, "schedulingStatus"));
    if ("PUBLISHED".equals(status)) {
      throw new BusinessException(409, "ALREADY_PUBLISHED", "排产结果已发布，禁止重复发布");
    }
    if (!"FEASIBLE".equals(status)) {
      throw new BusinessException(409, "RESULT_NOT_FEASIBLE", "仅可行（FEASIBLE）的排产结果可以发布，当前为 " + status);
    }
    if (mapper.countIncompleteScheduled(resultId) > 0) {
      throw new BusinessException(409, "RESULT_INCOMPLETE", "存在未分配设备、人员或时间的已排产明细，无法派工");
    }
    if (mapper.markPublished(resultId) != 1) {
      throw new BusinessException(409, "ALREADY_PUBLISHED", "排产结果状态已变化，请刷新后重试");
    }
    int created = mapper.createFromResult(resultId);
    List<DispatchView> dispatches = mapper.listByResult(resultId);
    LOG.info("Published taskId={} resultId={} dispatches={}", taskId, resultId, created);
    return new PublishResult(taskId, resultId, (int) number(result, "versionNo"), "PUBLISHED",
        created, dispatches);
  }

  public List<DispatchView> list(DispatchQuery query) {
    return mapper.list(query);
  }

  public DispatchView get(long id) {
    DispatchView view = mapper.findView(id);
    if (view == null) throw BusinessException.notFound("派工单");
    return view;
  }

  @Transactional
  public DispatchView changeStatus(long id, DispatchStatusRequest request) {
    String current = mapper.lockStatus(id);
    if (current == null) throw BusinessException.notFound("派工单");
    DispatchStatus from = DispatchStatus.valueOf(current);
    DispatchStatus to = request.status();
    if (!from.canMoveTo(to)) {
      throw new BusinessException(409, "ILLEGAL_TRANSITION",
          "非法状态转换：" + from + " 不能变为 " + to + "，允许：" + from.next());
    }
    if (to == DispatchStatus.COMPLETED) {
      ensureFullyReported(id);
    }
    String remark = request.remark() == null || request.remark().isBlank() ? null : request.remark().trim();
    if (mapper.changeStatus(id, from.name(), to.name(), remark) != 1) {
      throw new BusinessException(409, "RETRY_CONFLICT", "派工单状态已变化，请刷新后重试");
    }
    return get(id);
  }

  /**
   * 手动完工不能跳过报工与审核：已审核通过的累计报工数（合格+次品）须达到派工数量，且没有待审核的报工单。
   * 合格数达标时审核会自动完工；手动完工用于"报满但含次品"等需要班组长收口的情况。
   */
  private void ensureFullyReported(long id) {
    Map<String, Object> progress = mapper.reportProgress(id);
    long dispatchQty = number(progress, "dispatchQty");
    long approvedQty = number(progress, "approvedQty");
    if (number(progress, "pendingCount") > 0) {
      throw new BusinessException(409, "REPORT_PENDING_AUDIT", "还有待审核的报工单，请先审核后再完工");
    }
    if (approvedQty < dispatchQty) {
      throw new BusinessException(409, "REPORT_NOT_ENOUGH",
          "已审核通过的报工数 " + approvedQty + " 件，未达到派工数量 " + dispatchQty + " 件，请先报工并审核后再完工");
    }
  }

  /** H2 与 MySQL 返回的列名大小写不同，按忽略大小写取值。 */
  private static Object value(Map<String, Object> row, String key) {
    for (var e : row.entrySet()) {
      if (e.getKey().equalsIgnoreCase(key)) return e.getValue();
    }
    return null;
  }

  private static long number(Map<String, Object> row, String key) {
    return ((Number) value(row, key)).longValue();
  }
}
