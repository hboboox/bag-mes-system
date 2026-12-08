package com.example.mes.scheduling.mapper;

import com.example.mes.scheduling.entity.*;
import java.util.List;
import org.apache.ibatis.annotations.*;

public interface SchedulingTaskMapper {
  SchedulingTask findById(@Param("id") Long id);

  SchedulingTask lockById(@Param("id") Long id);

  List<SchedulingTask> findAll(@Param("limit") int limit, @Param("offset") int offset);

  int insert(SchedulingTask task);

  int insertParam(SchedulingStrategyParam param);

  int insertWorkOrder(@Param("taskId") Long taskId, @Param("workOrderId") Long workOrderId);

  int reserve(@Param("taskId") Long taskId, @Param("workOrderId") Long workOrderId);

  int cancel(@Param("id") Long id);

  int releaseReservations(@Param("taskId") Long taskId);

  @Select("SELECT COUNT(*) FROM work_order_reservation WHERE work_order_id=#{id}")
  int reservationCount(Long id);

  @Select("SELECT COUNT(*) FROM task_work_order WHERE work_order_id=#{id}")
  int historyCount(Long id);

  @Select(
      "SELECT work_order_id FROM task_work_order WHERE task_id=#{taskId} ORDER BY work_order_id")
  List<Long> workOrderIds(Long taskId);

  @Select("SELECT * FROM scheduling_strategy_param WHERE task_id=#{taskId}")
  SchedulingStrategyParam findParam(Long taskId);
}
