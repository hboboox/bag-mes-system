package com.example.mes.scheduling.mapper;

import com.example.mes.scheduling.entity.WorkOrder;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface WorkOrderMapper {
  WorkOrder findById(@Param("id") Long id);

  WorkOrder lockById(@Param("id") Long id);

  List<WorkOrder> findAll(@Param("limit") int limit, @Param("offset") int offset);

  int insert(WorkOrder entity);

  int update(WorkOrder entity);

  int delete(@Param("id") Long id);
}
