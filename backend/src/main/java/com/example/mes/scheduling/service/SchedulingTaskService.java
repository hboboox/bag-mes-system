package com.example.mes.scheduling.service;

import com.example.mes.scheduling.dto.SchedulingTaskRequest;
import java.util.*;

public interface SchedulingTaskService {
  Map<String, Object> submit(String requestKey, SchedulingTaskRequest request);

  Map<String, Object> get(Long id);

  List<Map<String, Object>> list(int limit, int offset);

  Map<String, Object> changeStatus(Long id, String target);

  Map<String, Object> inputs(Long id);
}
