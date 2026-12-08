package com.example.mes.scheduling.mapper;

import com.example.mes.scheduling.entity.Equipment;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface EquipmentMapper {
  Equipment findById(@Param("id") Long id);

  Equipment lockById(@Param("id") Long id);

  List<Equipment> findAll(@Param("limit") int limit, @Param("offset") int offset);

  int insert(Equipment entity);

  int update(Equipment entity);

  int delete(@Param("id") Long id);
}
