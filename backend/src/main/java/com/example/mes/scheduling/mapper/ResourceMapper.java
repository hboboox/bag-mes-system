package com.example.mes.scheduling.mapper;

import com.example.mes.scheduling.entity.*;
import java.util.List;
import org.apache.ibatis.annotations.Select;

public interface ResourceMapper {
  @Select("SELECT * FROM equipment ORDER BY id")
  List<Equipment> equipment();

  @Select("SELECT * FROM equipment_operation_capability ORDER BY equipment_id,operation_code")
  List<EquipmentOperationCapability> capabilities();

  @Select("SELECT * FROM `shift` ORDER BY start_time,id")
  List<Shift> shifts();

  @Select("SELECT * FROM equipment_shift ORDER BY equipment_id,shift_id")
  List<EquipmentShift> equipmentShifts();

  @Select("SELECT * FROM worker ORDER BY id")
  List<Worker> workers();

  @Select("SELECT * FROM worker_skill ORDER BY worker_id,skill_code")
  List<WorkerSkill> workerSkills();

  @Select("SELECT * FROM worker_shift ORDER BY worker_id,shift_id")
  List<WorkerShift> workerShifts();
}
