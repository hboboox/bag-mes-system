
package com.example.mes.closedloop.controller;

import com.example.mes.closedloop.dto.ProductionReportRequest;
import com.example.mes.closedloop.enums.ReportAuditStatus;
import com.example.mes.closedloop.service.ProductionReportService;
import com.example.mes.closedloop.vo.ProductionReportView;
import com.example.mes.scheduling.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/production-reports")
public class ProductionReportController {
  private final ProductionReportService service;

  public ProductionReportController(ProductionReportService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<ProductionReportView> submit(@Valid @RequestBody ProductionReportRequest request) {
    return ApiResponse.ok(service.submit(request));
  }

  @RequestMapping(path = "/{id}/audit", method = {RequestMethod.PATCH, RequestMethod.POST})
  public ApiResponse<ProductionReportView> audit(
      @PathVariable @Positive long id, @Valid @RequestBody ProductionReportRequest.Audit request) {
    return ApiResponse.ok(service.audit(id, request));
  }

  @GetMapping("/{id}")
  public ApiResponse<ProductionReportView> get(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.get(id));
  }

  @GetMapping
  public ApiResponse<List<ProductionReportView>> list(
      @RequestParam(required = false) @Positive Long workOrderId,
      @RequestParam(required = false) @Positive Long workDispatchId,
      @RequestParam(required = false) @Positive Long workerId,
      @RequestParam(required = false) ReportAuditStatus auditStatus,
      @RequestParam(required = false) Boolean abnormalFlag,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.list(workOrderId, workDispatchId, workerId, auditStatus, abnormalFlag, limit, offset));
  }
}
