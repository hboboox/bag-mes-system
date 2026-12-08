
package com.example.mes.closedloop.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface WorkOrderMaterialsMapper {
  record OrderInput(long id, String productCode, int quantity) {}

  @Select("SELECT id, product_code, quantity FROM work_order WHERE id=#{id}")
  OrderInput find(long id);

  @Select("SELECT id, product_code, quantity FROM work_order WHERE id=#{id} FOR UPDATE")
  OrderInput lock(long id);

  @Update("UPDATE work_order SET material_ready=#{ready} WHERE id=#{id}")
  void updateMaterialReady(@Param("id") long id, @Param("ready") boolean ready);
}
