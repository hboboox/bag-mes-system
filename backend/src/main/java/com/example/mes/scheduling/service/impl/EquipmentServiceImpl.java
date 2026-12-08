package com.example.mes.scheduling.service.impl;

import com.example.mes.scheduling.dto.EquipmentRequest;
import com.example.mes.scheduling.entity.Equipment;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.EquipmentMapper;
import com.example.mes.scheduling.service.EquipmentService;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EquipmentServiceImpl implements EquipmentService {
  private final EquipmentMapper mapper;

  public EquipmentServiceImpl(EquipmentMapper mapper) {
    this.mapper = mapper;
  }

  private Equipment apply(Equipment e, EquipmentRequest r) {
    e.setEquipmentCode(r.equipmentCode().toUpperCase(Locale.ROOT));
    e.setEquipmentName(r.equipmentName().trim());
    e.setEquipmentType(r.equipmentType());
    e.setStatus(r.status().name());
    return e;
  }

  @Override
  @Transactional
  public Equipment create(EquipmentRequest r) {
    Equipment e = apply(new Equipment(), r);
    mapper.insert(e);
    return get(e.getId());
  }

  @Override
  public Equipment get(Long id) {
    Equipment e = mapper.findById(id);
    if (e == null) throw BusinessException.notFound("设备");
    return e;
  }

  @Override
  public List<Equipment> list(int limit, int offset) {
    return mapper.findAll(limit, offset);
  }

  @Override
  @Transactional
  public Equipment update(Long id, EquipmentRequest r) {
    Equipment e = mapper.lockById(id);
    if (e == null) throw BusinessException.notFound("设备");
    mapper.update(apply(e, r));
    return get(id);
  }

  @Override
  @Transactional
  public void delete(Long id) {
    Equipment e = mapper.lockById(id);
    if (e == null) throw BusinessException.notFound("设备");
    mapper.delete(id);
  }
}
