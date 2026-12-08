package com.example.mes.scheduling.controller;

import com.example.mes.scheduling.common.ApiResponse;
import com.example.mes.scheduling.dto.OperationRequest;
import com.example.mes.scheduling.entity.Operation;
import com.example.mes.scheduling.service.OperationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/operations")
public class OperationController {
  private final OperationService service;

  public OperationController(OperationService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<Operation> create(@Valid @RequestBody OperationRequest request) {
    return ApiResponse.ok(service.create(request));
  }

  @GetMapping
  public ApiResponse<List<Operation>> list(
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.list(limit, offset));
  }

  @GetMapping("/{id}")
  public ApiResponse<Operation> get(@PathVariable @Positive Long id) {
    return ApiResponse.ok(service.get(id));
  }

  @PutMapping("/{id}")
  public ApiResponse<Operation> update(
      @PathVariable @Positive Long id, @Valid @RequestBody OperationRequest request) {
    return ApiResponse.ok(service.update(id, request));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(@PathVariable @Positive Long id) {
    service.delete(id);
    return ApiResponse.ok(null);
  }
}
