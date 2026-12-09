package com.example.mes.closedloop.controller;

import com.example.mes.closedloop.dto.StandardWorkOrderRequest;
import com.example.mes.closedloop.service.WorkOrderRoutingService;
import com.example.mes.closedloop.vo.WorkOrderRouting.Routing;
import com.example.mes.scheduling.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * 新建生产工单（自动带 6 道标准工序）与工艺路线查询。
 * 实验三原有 POST /api/work-orders 只建工单头且必须显式传 materialReady/status，保持不变（ADR-013）。
 */
@RestController
@RequestMapping("/api/work-orders")
public class WorkOrderRoutingController {
  private final WorkOrderRoutingService service;

  public WorkOrderRoutingController(WorkOrderRoutingService service) {
    this.service = service;
  }

  @PostMapping("/with-routing")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<Routing> create(@Valid @RequestBody StandardWorkOrderRequest request) {
    return ApiResponse.ok(service.create(request));
  }

  @GetMapping("/{id}/routing")
  public ApiResponse<Routing> routing(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.routing(id));
  }
}
