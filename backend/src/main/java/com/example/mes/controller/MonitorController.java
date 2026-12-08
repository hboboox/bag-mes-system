package com.example.mes.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.mes.entity.OperationLog;
import com.example.mes.service.OperationLogService;
import com.example.mes.vo.PageVO;
import com.example.mes.vo.Result;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/**
 * 系统监控接口：操作日志 / 接口耗时查询。
 */
@RestController
@RequestMapping("/api/v1/monitor")
@RequiredArgsConstructor
public class MonitorController {

    private final OperationLogService operationLogService;

    @GetMapping("/operation-logs")
    public Result<PageVO<OperationLog>> operationLogs(
            @RequestParam(defaultValue = "1") @Min(1) long page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(200) long size,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) @Size(max = 64) String traceId,
            @RequestParam(required = false) @Size(max = 255) String uri) {
        return Result.success(operationLogService.page(page, size, success, traceId, uri));
    }
}
