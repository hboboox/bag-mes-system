package com.example.mes.closedloop.controller;

import com.example.mes.scheduling.common.ApiResponse;
import com.example.mes.scheduling.mapper.ResourceMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 资源状态看板（只读）：设备及其工序能力、操作工及其技能、班次。
 * 复用实验三 ResourceMapper，不新增表；人员没有独立的维护接口，这里只做展示。
 */
@RestController
public class ResourceController {
  private final ResourceMapper resources;

  public ResourceController(ResourceMapper resources) {
    this.resources = resources;
  }

  @GetMapping("/api/resources")
  public ApiResponse<Map<String, Object>> overview() {
    var caps = resources.capabilities().stream()
        .collect(Collectors.groupingBy(c -> c.getEquipmentId(), LinkedHashMap::new, Collectors.toList()));
    var skills = resources.workerSkills().stream()
        .collect(Collectors.groupingBy(s -> s.getWorkerId(), LinkedHashMap::new, Collectors.toList()));
    List<Map<String, Object>> equipment = resources.equipment().stream().map(e -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", e.getId());
      m.put("equipmentCode", e.getEquipmentCode());
      m.put("equipmentName", e.getEquipmentName());
      m.put("equipmentType", e.getEquipmentType());
      m.put("status", e.getStatus());
      m.put("capabilities", caps.getOrDefault(e.getId(), List.of()).stream()
          .map(c -> Map.of("operationCode", c.getOperationCode(), "speedFactor", c.getSpeedFactor()))
          .toList());
      return m;
    }).toList();
    List<Map<String, Object>> workers = resources.workers().stream().map(w -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", w.getId());
      m.put("workerCode", w.getWorkerCode());
      m.put("workerName", w.getWorkerName());
      m.put("status", w.getStatus());
      m.put("skills", skills.getOrDefault(w.getId(), List.of()).stream()
          .map(s -> Map.of("skillCode", s.getSkillCode(), "validUntil", s.getValidUntil()))
          .toList());
      return m;
    }).toList();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("equipment", equipment);
    body.put("workers", workers);
    body.put("shifts", resources.shifts());
    return ApiResponse.ok(body);
  }
}
