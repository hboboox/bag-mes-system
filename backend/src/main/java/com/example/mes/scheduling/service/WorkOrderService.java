package com.example.mes.scheduling.service;

import com.example.mes.scheduling.dto.WorkOrderRequest;
import com.example.mes.scheduling.entity.WorkOrder;
import java.util.List;

public interface WorkOrderService {
  WorkOrder create(WorkOrderRequest request);

  WorkOrder get(Long id);

  List<WorkOrder> list(int limit, int offset);

  WorkOrder update(Long id, WorkOrderRequest request);

  void delete(Long id);
}
