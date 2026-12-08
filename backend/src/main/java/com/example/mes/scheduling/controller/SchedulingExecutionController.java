package com.example.mes.scheduling.controller;

import com.example.mes.scheduling.common.ApiResponse;
import com.example.mes.scheduling.entity.SchedulingResultDetail;
import com.example.mes.scheduling.service.SchedulingExecutionService;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/scheduling-tasks/{id}")
public class SchedulingExecutionController {
  private final SchedulingExecutionService service;

  public SchedulingExecutionController(SchedulingExecutionService service) {
    this.service = service;
  }

  @PostMapping("/execute")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<SchedulingExecutionService.Execution> execute(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.execute(id));
  }

  @PostMapping("/compare")
  public ApiResponse<SchedulingExecutionService.Comparison> compare(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.compare(id));
  }

  @GetMapping("/results")
  public ApiResponse<List<SchedulingResultDetail>> results(@PathVariable @Positive long id,
      @RequestParam(required=false) @Positive Long workOrderId,
      @RequestParam(required=false) @Positive Long equipmentId,
      @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(defaultValue="50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue="0") @Min(0) int offset) {
    return ApiResponse.ok(service.details(id, workOrderId, equipmentId, date, limit, offset));
  }
}
