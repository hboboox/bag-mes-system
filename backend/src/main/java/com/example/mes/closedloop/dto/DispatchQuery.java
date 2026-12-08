package com.example.mes.closedloop.dto;

import com.example.mes.closedloop.enums.DispatchStatus;

/** GET /api/dispatches 的筛选条件，全部可选。 */
public record DispatchQuery(
    DispatchStatus status, Long workerId, Long workOrderId, Long taskId, int limit, int offset) {}
