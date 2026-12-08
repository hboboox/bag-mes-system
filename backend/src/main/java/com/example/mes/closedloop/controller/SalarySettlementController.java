
package com.example.mes.closedloop.controller;

import com.example.mes.closedloop.dto.SalarySettlementRequest;
import com.example.mes.closedloop.enums.SettlementStatus;
import com.example.mes.closedloop.service.SalarySettlementService;
import com.example.mes.closedloop.vo.SalarySettlementView;
import com.example.mes.closedloop.vo.SalarySettlementView.BatchResult;
import com.example.mes.closedloop.vo.SalarySettlementView.SearchResult;
import com.example.mes.scheduling.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/salary-settlements")
public class SalarySettlementController {
  private final SalarySettlementService service;

  public SalarySettlementController(SalarySettlementService service) {
    this.service = service;
  }

  @PostMapping("/calculate")
  public ApiResponse<BatchResult> calculate(@Valid @RequestBody SalarySettlementRequest request) {
    return ApiResponse.ok(service.calculate(request));
  }

  @GetMapping
  public ApiResponse<List<SalarySettlementView>> list(
      @RequestParam(required = false) @Positive Long workerId,
      @RequestParam(required = false) String settlePeriod,
      @RequestParam(required = false) SettlementStatus status,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.details(workerId, settlePeriod, status, limit, offset));
  }

  @GetMapping(params = "includeTotals=true")
  public ApiResponse<SearchResult> listWithTotals(
      @RequestParam(required = false) @Positive Long workerId,
      @RequestParam(required = false) String settlePeriod,
      @RequestParam(required = false) SettlementStatus status,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.listWithTotals(workerId, settlePeriod, status, limit, offset));
  }
}
