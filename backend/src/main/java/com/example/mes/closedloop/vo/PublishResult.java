package com.example.mes.closedloop.vo;

import java.util.List;

/** 排产结果发布结果：发布后的结果状态与本次生成的派工单。 */
public record PublishResult(
    long taskId, long resultId, int versionNo, String schedulingStatus, int dispatchCount,
    List<DispatchView> dispatches) {}
