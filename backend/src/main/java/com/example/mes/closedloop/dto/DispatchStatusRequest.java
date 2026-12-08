package com.example.mes.closedloop.dto;

import com.example.mes.closedloop.enums.DispatchStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** PATCH /api/dispatches/{id}/status 请求体；remark 为空时保留原备注。 */
public record DispatchStatusRequest(@NotNull DispatchStatus status, @Size(max = 500) String remark) {}
