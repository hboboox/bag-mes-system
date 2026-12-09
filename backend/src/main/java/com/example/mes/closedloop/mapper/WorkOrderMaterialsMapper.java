
package com.example.mes.closedloop.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface WorkOrderMaterialsMapper {
  record OrderInput(long id, String productCode, int quantity) {}

  @Select("SELECT id, product_code, quantity FROM work_order WHERE id=#{id}")
  OrderInput find(long id);

  @Select("SELECT id, product_code, quantity FROM work_order WHERE id=#{id} FOR UPDATE")
  OrderInput lock(long id);

  record ReadyOrder(long id, String orderNo, String productCode, int quantity) {}

  @Select("SELECT order_no FROM work_order WHERE id=#{id}")
  String orderNo(long id);

  /**
   * 已标记齐套、尚未进入可行/已发布排产结果的已下达工单（库存变动后需要复核的范围，ADR-014）。
   * 已排产的工单视为物料已投入生产，不随后续盘点改变齐套标记。
   */
  @Select("""
      SELECT w.id, w.order_no, w.product_code, w.quantity FROM work_order w
      WHERE w.status='RELEASED' AND w.material_ready=TRUE AND w.product_code IS NOT NULL
        AND NOT EXISTS (SELECT 1 FROM scheduling_result_detail d JOIN scheduling_result r ON r.id=d.result_id
                        WHERE d.work_order_id=w.id AND r.scheduling_status IN ('FEASIBLE','PUBLISHED'))
      ORDER BY w.id FOR UPDATE
      """)
  List<ReadyOrder> lockReadyUnscheduled();

  @Update("UPDATE work_order SET material_ready=#{ready} WHERE id=#{id}")
  void updateMaterialReady(@Param("id") long id, @Param("ready") boolean ready);
}
