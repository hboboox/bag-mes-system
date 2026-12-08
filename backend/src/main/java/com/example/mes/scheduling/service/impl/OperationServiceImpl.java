package com.example.mes.scheduling.service.impl;

import com.example.mes.scheduling.dto.OperationRequest;
import com.example.mes.scheduling.entity.*;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.OperationMapper;
import com.example.mes.scheduling.service.OperationService;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperationServiceImpl implements OperationService {
  private final OperationMapper mapper;
  private final WorkOrderGuard guard;

  public OperationServiceImpl(OperationMapper mapper, WorkOrderGuard guard) {
    this.mapper = mapper;
    this.guard = guard;
  }

  private Operation apply(Operation o, OperationRequest r) {
    o.setWorkOrderId(r.workOrderId());
    o.setOperationCode(r.operationCode());
    o.setOperationName(r.operationName().trim());
    o.setSequenceNo(r.sequenceNo());
    o.setStandardProcessingTime(r.standardProcessingTime());
    o.setPredecessorOperationId(r.predecessorOperationId());
    o.setRequiredSkillCode(r.requiredSkillCode());
    return o;
  }

  @Override
  @Transactional
  public Operation create(OperationRequest r) {
    guard.assertMutable(guard.lock(r.workOrderId()));
    List<Operation> route = mapper.findByWorkOrderId(r.workOrderId());
    Long predecessor = route.isEmpty() ? null : route.get(route.size() - 1).getId();
    if (r.sequenceNo() != route.size() + 1
        || !Objects.equals(predecessor, r.predecessorOperationId()))
      throw BusinessException.conflict("工序必须末尾追加，序号连续且前驱为上一道工序");
    Operation o = apply(new Operation(), r);
    mapper.insert(o);
    return get(o.getId());
  }

  @Override
  public Operation get(Long id) {
    Operation o = mapper.findById(id);
    if (o == null) throw BusinessException.notFound("工序");
    return o;
  }

  @Override
  public List<Operation> list(int limit, int offset) {
    return mapper.findAll(limit, offset);
  }

  @Override
  @Transactional
  public Operation update(Long id, OperationRequest r) {
    Operation initial = get(id);
    guard.assertMutable(guard.lock(initial.getWorkOrderId()));
    Operation o = get(id);
    if (!Objects.equals(o.getWorkOrderId(), r.workOrderId())
        || !Objects.equals(o.getSequenceNo(), r.sequenceNo())
        || !Objects.equals(o.getPredecessorOperationId(), r.predecessorOperationId()))
      throw BusinessException.conflict("不允许跨工单移动或改写工序顺序/前驱");
    mapper.update(apply(o, r));
    return get(id);
  }

  @Override
  @Transactional
  public void delete(Long id) {
    Operation initial = get(id);
    guard.assertMutable(guard.lock(initial.getWorkOrderId()));
    Operation o = get(id);
    List<Operation> route = mapper.findByWorkOrderId(o.getWorkOrderId());
    if (!Objects.equals(route.get(route.size() - 1).getId(), id))
      throw BusinessException.conflict("只能删除末尾工序，避免断链");
    mapper.delete(id);
  }
}
