package com.example.mes.scheduling.controller;

import com.example.mes.scheduling.common.ApiResponse;
import com.example.mes.scheduling.dto.*;
import com.example.mes.scheduling.service.SchedulingTaskService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/scheduling-tasks")
public class SchedulingTaskController {
  private final SchedulingTaskService service;

  public SchedulingTaskController(SchedulingTaskService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<Map<String, Object>> submit(
      @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String key,
      @Valid @RequestBody SchedulingTaskRequest request) {
    return ApiResponse.ok(service.submit(key, request));
  }

  @GetMapping
  public ApiResponse<List<Map<String, Object>>> list(
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.list(limit, offset));
  }

  @GetMapping("/{id}")
  public ApiResponse<Map<String, Object>> get(@PathVariable @Positive Long id) {
    return ApiResponse.ok(service.get(id));
  }

  @GetMapping("/{id}/inputs")
  public ApiResponse<Map<String, Object>> inputs(@PathVariable @Positive Long id) {
    return ApiResponse.ok(service.inputs(id));
  }

  @PatchMapping("/{id}/status")
  public ApiResponse<Map<String, Object>> status(
      @PathVariable @Positive Long id, @Valid @RequestBody TaskStatusRequest request) {
    return ApiResponse.ok(service.changeStatus(id, request.status()));
  }

  @PostMapping("/{id}/cancel")
  public ApiResponse<Map<String, Object>> cancel(@PathVariable @Positive Long id) {
    return ApiResponse.ok(service.changeStatus(id, "CANCELLED"));
  }
}
