package com.example.mes.closedloop.mapper;

import com.example.mes.closedloop.dto.DispatchQuery;
import com.example.mes.closedloop.vo.DispatchView;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.*;

/** 派工单持久层（注解 SQL，风格与实验三 ExecutionMapper 一致）。 */
public interface DispatchMapper {

  /** 任务最新版本的排产结果，加行锁防止并发发布。 */
  @Select("""
      SELECT id, task_id AS taskId, version_no AS versionNo, scheduling_status AS schedulingStatus
      FROM scheduling_result WHERE task_id=#{taskId} ORDER BY version_no DESC LIMIT 1 FOR UPDATE
      """)
  Map<String, Object> lockLatestResult(long taskId);

  @Update("UPDATE scheduling_result SET scheduling_status='PUBLISHED' WHERE id=#{resultId} AND scheduling_status='FEASIBLE'")
  int markPublished(long resultId);

  @Select("""
      SELECT COUNT(*) FROM scheduling_result_detail
      WHERE result_id=#{resultId} AND scheduling_status='SCHEDULED'
        AND (worker_id IS NULL OR equipment_id IS NULL OR start_time IS NULL OR end_time IS NULL)
      """)
  int countIncompleteScheduled(long resultId);

  /** 每条 SCHEDULED 明细生成一张 DISPATCHED 派工单，派工数量取工单整批数量。 */
  @Insert("""
      INSERT INTO work_dispatch(dispatch_no, scheduling_result_detail_id, work_order_id, operation_id,
                                equipment_id, worker_id, dispatch_qty, plan_start_time, plan_end_time, status)
      SELECT CONCAT('WD-', d.result_id, '-', d.id), d.id, d.work_order_id, d.operation_id,
             d.equipment_id, d.worker_id, w.quantity, d.start_time, d.end_time, 'DISPATCHED'
      FROM scheduling_result_detail d JOIN work_order w ON w.id=d.work_order_id
      WHERE d.result_id=#{resultId} AND d.scheduling_status='SCHEDULED'
      ORDER BY d.start_time, d.id
      """)
  int createFromResult(long resultId);

  String VIEW = """
      SELECT d.id, d.dispatch_no, d.scheduling_result_detail_id, sd.result_id, r.task_id,
             d.work_order_id, w.order_no, w.product_name, w.product_code,
             d.operation_id, o.operation_code, o.operation_name, o.sequence_no,
             d.equipment_id, e.equipment_code, e.equipment_name,
             d.worker_id, k.worker_code, k.worker_name,
             d.dispatch_qty, d.plan_start_time, d.plan_end_time, d.status, d.remark, d.created_at, d.updated_at
      FROM work_dispatch d
      JOIN scheduling_result_detail sd ON sd.id=d.scheduling_result_detail_id
      JOIN scheduling_result r ON r.id=sd.result_id
      JOIN work_order w ON w.id=d.work_order_id
      JOIN operation o ON o.id=d.operation_id
      JOIN equipment e ON e.id=d.equipment_id
      JOIN worker k ON k.id=d.worker_id
      """;

  @Select({"<script>", VIEW, "<where>",
      "<if test='status != null'> AND d.status=#{status}</if>",
      "<if test='workerId != null'> AND d.worker_id=#{workerId}</if>",
      "<if test='workOrderId != null'> AND d.work_order_id=#{workOrderId}</if>",
      "<if test='taskId != null'> AND r.task_id=#{taskId}</if>",
      "</where>",
      " ORDER BY d.plan_start_time, d.id LIMIT #{limit} OFFSET #{offset}",
      "</script>"})
  List<DispatchView> list(DispatchQuery query);

  @Select({VIEW, " WHERE sd.result_id=#{resultId} ORDER BY d.plan_start_time, d.id"})
  List<DispatchView> listByResult(long resultId);

  @Select({VIEW, " WHERE d.id=#{id}"})
  DispatchView findView(long id);

  @Select("SELECT status FROM work_dispatch WHERE id=#{id} FOR UPDATE")
  String lockStatus(long id);

  /**
   * 手动完工前的报工核对：派工数量、已审核通过的累计报工数（合格+次品）、待审核报工单数。
   * 调用方须已通过 {@link #lockStatus} 锁住派工行，与报工提交/审核串行。
   */
  @Select("""
      SELECT d.dispatch_qty AS dispatchQty,
             COALESCE(SUM(CASE WHEN r.audit_status='APPROVED' THEN r.report_qty END), 0) AS approvedQty,
             COUNT(CASE WHEN r.audit_status='PENDING' THEN 1 END) AS pendingCount
      FROM work_dispatch d LEFT JOIN production_report r ON r.work_dispatch_id=d.id
      WHERE d.id=#{id} GROUP BY d.dispatch_qty
      """)
  Map<String, Object> reportProgress(long id);

  @Update("""
      UPDATE work_dispatch SET status=#{to}, remark=COALESCE(#{remark}, remark)
      WHERE id=#{id} AND status=#{from}
      """)
  int changeStatus(@Param("id") long id, @Param("from") String from, @Param("to") String to,
      @Param("remark") String remark);
}
