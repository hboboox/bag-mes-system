package com.example.mes.scheduling.service;

import com.example.mes.scheduling.dto.EquipmentRequest;
import com.example.mes.scheduling.entity.Equipment;
import java.util.List;

public interface EquipmentService {
  Equipment create(EquipmentRequest request);

  Equipment get(Long id);

  List<Equipment> list(int limit, int offset);

  Equipment update(Long id, EquipmentRequest request);

  void delete(Long id);
}
