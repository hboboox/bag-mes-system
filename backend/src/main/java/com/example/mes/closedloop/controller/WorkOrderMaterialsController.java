
package com.example.mes.closedloop.controller;

import com.example.mes.closedloop.dto.KittingRequest;
import com.example.mes.closedloop.service.WorkOrderMaterialsService;
import com.example.mes.closedloop.vo.WorkOrderMaterials.KittingResult;
import com.example.mes.closedloop.vo.WorkOrderMaterials.Requirements;
import com.example.mes.scheduling.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/work-orders/{id}")
public class WorkOrderMaterialsController {
  private final WorkOrderMaterialsService service;

  public WorkOrderMaterialsController(WorkOrderMaterialsService service) {
    this.service = service;
  }

  @GetMapping("/bom-requirements")
  public ApiResponse<Requirements> requirements(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.requirements(id));
  }

  @PostMapping("/kitting-check")
  public ApiResponse<KittingResult> check(
      @PathVariable @Positive long id, @Valid @RequestBody(required = false) KittingRequest request) {
    return ApiResponse.ok(service.check(id, request));
  }
}
