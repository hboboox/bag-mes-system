package com.example.mes.scheduling.mapper;

import com.example.mes.scheduling.entity.Operation;
import com.example.mes.scheduling.entity.WorkOrder;
import com.example.mes.scheduling.entity.SchedulingResult;
import com.example.mes.scheduling.entity.SchedulingResultDetail;
import com.example.mes.scheduling.service.DispatchPlanner.ResourceWindow;
import com.example.mes.scheduling.service.DispatchPlanner.Slot;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

public interface ExecutionMapper {
  @Select("SELECT id FROM equipment ORDER BY id FOR UPDATE")
  List<Long> lockEquipment();

  @Select("""
      SELECT w.* FROM task_work_order t JOIN work_order w ON w.id=t.work_order_id
      WHERE t.task_id=#{taskId} ORDER BY w.id FOR UPDATE
      """)
  List<WorkOrder> orders(long taskId);

  @Select("""
      SELECT o.* FROM task_work_order t JOIN operation o ON o.work_order_id=t.work_order_id
      WHERE t.task_id=#{taskId} ORDER BY o.work_order_id,o.sequence_no
      """)
  List<Operation> operations(long taskId);

  @Select("""
      SELECT e.id equipment_id, w.id worker_id, c.operation_code, s.skill_code, c.speed_factor,
             GREATEST(es.start_time, ws.start_time, #{start}) starts,
             LEAST(es.end_time, ws.end_time, s.valid_until, #{end}) ends
      FROM equipment e
      JOIN equipment_operation_capability c ON c.equipment_id=e.id
      JOIN equipment_shift ex ON ex.equipment_id=e.id JOIN shift es ON es.id=ex.shift_id
      JOIN worker_shift wx JOIN shift ws ON ws.id=wx.shift_id JOIN worker w ON w.id=wx.worker_id
      JOIN worker_skill s ON s.worker_id=w.id
      WHERE e.status='AVAILABLE' AND w.status='AVAILABLE'
        AND es.status='ACTIVE' AND ws.status='ACTIVE'
        AND GREATEST(es.start_time,ws.start_time,#{start}) < LEAST(es.end_time,ws.end_time,s.valid_until,#{end})
      ORDER BY c.operation_code,s.skill_code,e.id,w.id,starts,ends
      """)
  List<ResourceWindow> windows(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

  @Select("""
      SELECT d.equipment_id,d.worker_id,d.start_time starts,d.end_time ends,w.product_name product
      FROM scheduling_result_detail d
      JOIN scheduling_result r ON r.id=d.result_id
      JOIN work_order w ON w.id=d.work_order_id
      WHERE d.scheduling_status='SCHEDULED' AND r.scheduling_status IN ('FEASIBLE','PUBLISHED')
        AND d.start_time < #{end} AND d.end_time > #{from}
      ORDER BY d.start_time,d.id
      """)
  List<Slot> booked(@Param("from") LocalDateTime from, @Param("end") LocalDateTime end);

  @Options(useGeneratedKeys=true,keyProperty="id")
  @Insert("""
      INSERT INTO scheduling_result(task_id,version_no,algorithm_version,input_snapshot,scheduling_status)
      VALUES(#{taskId},#{versionNo},#{algorithmVersion},#{inputSnapshot},#{schedulingStatus})
      """)
  int saveResult(SchedulingResult result);

  @Insert({"<script>",
      "INSERT INTO scheduling_result_detail(result_id,work_order_id,operation_id,equipment_id,worker_id,start_time,end_time,scheduling_status,conflict_reason,allocation_reason) VALUES",
      "<foreach collection='rows' item='r' separator=','>",
      "(#{resultId},#{r.workOrderId},#{r.operationId},#{r.equipmentId},#{r.workerId},#{r.startTime},#{r.endTime},#{r.schedulingStatus},#{r.conflictReason},#{r.allocationReason})",
      "</foreach></script>"})
  int saveDetails(@Param("resultId") long resultId, @Param("rows") List<SchedulingResultDetail> rows);

  @Update("UPDATE scheduling_task SET status='COMPLETED' WHERE id=#{id} AND status='PENDING'")
  int complete(long id);

  @Select({"<script>",
      "SELECT d.* FROM scheduling_result_detail d JOIN scheduling_result r ON r.id=d.result_id WHERE r.task_id=#{taskId}",
      "<if test='workOrderId != null'> AND d.work_order_id=#{workOrderId}</if>",
      "<if test='equipmentId != null'> AND d.equipment_id=#{equipmentId}</if>",
      "<if test='dayStart != null'> AND d.start_time &lt; #{dayEnd} AND d.end_time &gt; #{dayStart}</if>",
      " ORDER BY d.start_time IS NULL,d.start_time,d.id LIMIT #{limit} OFFSET #{offset}",
      "</script>"})
  List<SchedulingResultDetail> details(
      @Param("taskId") long taskId, @Param("workOrderId") Long workOrderId,
      @Param("equipmentId") Long equipmentId, @Param("dayStart") LocalDateTime dayStart,
      @Param("dayEnd") LocalDateTime dayEnd, @Param("limit") int limit, @Param("offset") int offset);
}
