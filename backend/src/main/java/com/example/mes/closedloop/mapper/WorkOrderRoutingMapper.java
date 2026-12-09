package com.example.mes.closedloop.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Select;

public interface WorkOrderRoutingMapper {
  record DispatchState(long operationId, String dispatchNo, String status) {}

  @Select("SELECT COUNT(*) FROM work_order WHERE order_no=#{orderNo}")
  int countOrderNo(String orderNo);

  @Select("SELECT COUNT(*) FROM mes_bom WHERE parent_code=#{productCode}")
  int countBomChildren(String productCode);

  /** 同一工序可能多次派工（取消后重排），按 id 升序返回，调用方取最后一条。 */
  @Select("""
      SELECT operation_id, dispatch_no, status FROM work_dispatch
      WHERE work_order_id=#{workOrderId} ORDER BY id
      """)
  List<DispatchState> dispatches(long workOrderId);

  @Select("""
      SELECT DISTINCT d.operation_id FROM scheduling_result_detail d
      JOIN scheduling_result r ON r.id=d.result_id
      WHERE d.work_order_id=#{workOrderId} AND d.scheduling_status='SCHEDULED'
        AND r.scheduling_status IN ('FEASIBLE','PUBLISHED')
      """)
  List<Long> scheduledOperationIds(long workOrderId);
}
