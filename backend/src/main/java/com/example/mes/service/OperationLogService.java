package com.example.mes.service;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.mes.entity.OperationLog;
import com.example.mes.mapper.OperationLogMapper;
import com.example.mes.vo.PageVO;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 操作日志服务：审计切面写入，系统监控模块查询。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final OperationLogMapper operationLogMapper;

    /** 写日志失败不能影响业务请求，只记录告警 */
    public void save(OperationLog logEntry) {
        try {
            operationLogMapper.insert(logEntry);
        } catch (RuntimeException e) {
            log.warn("操作日志落库失败: {}", e.getMessage());
        }
    }

    public PageVO<OperationLog> page(long page, long size, Boolean success) {
        return page(page, size, success, null, null);
    }

    /** traceId 精确匹配；uri 为接口路径模糊匹配；minCostMs 只看慢请求。 */
    public PageVO<OperationLog> page(long page, long size, Boolean success, String traceId, String uri) {
        LambdaQueryWrapper<OperationLog> w = new LambdaQueryWrapper<OperationLog>()
                .eq(success != null, OperationLog::getSuccess, success)
                .eq(traceId != null && !traceId.isBlank(), OperationLog::getTraceId, traceId == null ? null : traceId.trim())
                .like(uri != null && !uri.isBlank(), OperationLog::getRequestUri, uri == null ? null : uri.trim())
                .orderByDesc(OperationLog::getId);
        return PageVO.of(operationLogMapper.selectPage(new Page<>(page, size), w));
    }
}
