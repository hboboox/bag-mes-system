package com.example.mes.scheduling.controller;

import com.example.mes.scheduling.common.ApiResponse;
import com.example.mes.scheduling.dto.WorkOrderRequest;
import com.example.mes.scheduling.entity.WorkOrder;
import com.example.mes.scheduling.service.WorkOrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/work-orders")
public class WorkOrderController {
  private final WorkOrderService service;

  public WorkOrderController(WorkOrderService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<WorkOrder> create(@Valid @RequestBody WorkOrderRequest request) {
    return ApiResponse.ok(service.create(request));
  }

  @GetMapping
  public ApiResponse<List<WorkOrder>> list(
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.list(limit, offset));
  }

  @GetMapping("/{id}")
  public ApiResponse<WorkOrder> get(@PathVariable @Positive Long id) {
    return ApiResponse.ok(service.get(id));
  }

  @PutMapping("/{id}")
  public ApiResponse<WorkOrder> update(
      @PathVariable @Positive Long id, @Valid @RequestBody WorkOrderRequest request) {
    return ApiResponse.ok(service.update(id, request));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(@PathVariable @Positive Long id) {
    service.delete(id);
    return ApiResponse.ok(null);
  }
}
