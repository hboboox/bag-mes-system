package com.example.mes.scheduling.service;

import com.example.mes.scheduling.dto.OperationRequest;
import com.example.mes.scheduling.entity.Operation;
import java.util.List;

public interface OperationService {
  Operation create(OperationRequest request);

  Operation get(Long id);

  List<Operation> list(int limit, int offset);

  Operation update(Long id, OperationRequest request);

  void delete(Long id);
}
