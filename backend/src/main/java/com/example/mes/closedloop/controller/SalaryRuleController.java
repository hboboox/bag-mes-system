
package com.example.mes.closedloop.controller;

import com.example.mes.closedloop.dto.SalaryRuleRequest;
import com.example.mes.closedloop.service.SalaryRuleService;
import com.example.mes.closedloop.vo.SalaryRuleView;
import com.example.mes.scheduling.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/salary-rules")
public class SalaryRuleController {
  private final SalaryRuleService service;

  public SalaryRuleController(SalaryRuleService service) {
    this.service = service;
  }

  @GetMapping
  public ApiResponse<List<SalaryRuleView>> list(
      @RequestParam(required = false) String ruleCode,
      @RequestParam(required = false) String operationCode,
      @RequestParam(required = false) Boolean enabled,
      @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
      @RequestParam(defaultValue = "0") @Min(0) int offset) {
    return ApiResponse.ok(service.list(ruleCode, operationCode, enabled, limit, offset));
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<SalaryRuleView> create(@Valid @RequestBody SalaryRuleRequest request) {
    return ApiResponse.ok(service.create(request));
  }

  @RequestMapping(path = "/{id}/enable", method = {RequestMethod.PATCH, RequestMethod.POST})
  public ApiResponse<SalaryRuleView> enable(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.enable(id));
  }

  @PostMapping("/{id}/disable")
  public ApiResponse<SalaryRuleView> disable(@PathVariable @Positive long id) {
    return ApiResponse.ok(service.disable(id));
  }
}
