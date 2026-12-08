package com.example.mes.closedloop.controller;

import com.example.mes.closedloop.dto.DispatchQuery;
import com.example.mes.closedloop.dto.DispatchStatusRequest;
import com.example.mes.closedloop.enums.DispatchStatus;
import com.example.mes.closedloop.service.DispatchService;
import com.example.mes.closedloop.vo.DispatchView;
import com.example.mes.closedloop.vo.PublishResult;
import com.example.mes.scheduling.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** 排产结果发布与车间派工：沿用实验三 /api/... + ApiResponse 契约（ADR-012）。 */
@RestController
public class DispatchController {
  private final DispatchService service;

  public DispatchController(DispatchService service) {
    this.service = service;
  }

  /** 发布任务最新版本的 FEASIBLE 排产结果，为每条 SCHEDULED 明细生成 DISPATCHED 派工单。 */
  @PostMapping("/api/scheduling-tasks/{taskId}/publish")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<PublishResult> publish(@PathVariable @Positive long taskId) {
    return ApiResponse.ok(service.publish(taskId));
  }

  @GetMapping("/api/dispatches")
  public ApiResponse<List<DispatchView>> list(
      @RequestParam(required = false) DispatchStatus status,
      @RequestParam(required = false) @Positive Long workerId,
      @RequestParam(required = false) @Positive Long workOrderId,
      @RequestParam(required = false) @Positive Long taskId,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(
        service.list(new DispatchQuery(status, workerId, workOrderId, taskId, limit, offset)));
  }

  @GetMapping("/api/dispatches/{id}")
  public ApiResponse<DispatchView> get(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.get(id));
  }

  @PatchMapping("/api/dispatches/{id}/status")
  public ApiResponse<DispatchView> changeStatus(
      @PathVariable @Positive long id, @Valid @RequestBody DispatchStatusRequest request) {
    return ApiResponse.ok(service.changeStatus(id, request));
  }
}
