package com.example.mes.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 接口操作日志（AOP 审计切面写入），对应表 mes_operation_log。
 */
@Data
@TableName("mes_operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String httpMethod;

    private String requestUri;

    /** 类名#方法名 */
    private String handler;

    private String requestArgs;

    /** 结果状态 */
    private Boolean success;

    private Integer resultCode;

    private String errorMsg;

    /** 耗时（毫秒） */
    private Long costMs;

    private String clientIp;

    /** 链路追踪号，与响应头 X-Trace-Id、ApiResponse.traceId 一致 */
    private String traceId;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
