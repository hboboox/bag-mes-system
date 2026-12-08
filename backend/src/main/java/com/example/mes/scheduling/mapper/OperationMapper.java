package com.example.mes.scheduling.mapper;

import com.example.mes.scheduling.entity.Operation;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface OperationMapper {
  Operation findById(@Param("id") Long id);

  Operation lockById(@Param("id") Long id);

  List<Operation> findAll(@Param("limit") int limit, @Param("offset") int offset);

  int insert(Operation entity);

  int update(Operation entity);

  int delete(@Param("id") Long id);

  List<Operation> findByWorkOrderId(@Param("workOrderId") Long workOrderId);
}
