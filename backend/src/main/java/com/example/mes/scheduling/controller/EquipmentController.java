package com.example.mes.scheduling.controller;

import com.example.mes.scheduling.common.ApiResponse;
import com.example.mes.scheduling.dto.EquipmentRequest;
import com.example.mes.scheduling.entity.Equipment;
import com.example.mes.scheduling.service.EquipmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/equipment")
public class EquipmentController {
  private final EquipmentService service;

  public EquipmentController(EquipmentService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<Equipment> create(@Valid @RequestBody EquipmentRequest request) {
    return ApiResponse.ok(service.create(request));
  }

  @GetMapping
  public ApiResponse<List<Equipment>> list(
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.list(limit, offset));
  }

  @GetMapping("/{id}")
  public ApiResponse<Equipment> get(@PathVariable @Positive Long id) {
    return ApiResponse.ok(service.get(id));
  }

  @PutMapping("/{id}")
  public ApiResponse<Equipment> update(
      @PathVariable @Positive Long id, @Valid @RequestBody EquipmentRequest request) {
    return ApiResponse.ok(service.update(id, request));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(@PathVariable @Positive Long id) {
    service.delete(id);
    return ApiResponse.ok(null);
  }
}
