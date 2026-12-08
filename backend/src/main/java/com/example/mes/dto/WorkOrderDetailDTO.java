package com.example.mes.dto;

import lombok.Data;

/**
 * 工单详情响应 DTO
 * 接口返回的4个核心字段中 data 字段的对象类型
 */
@Data // 使用 Lombok 自动生成 getter、setter 等方法
public class WorkOrderDetailDTO {

    /** 工单号 */
    private String workOrderNo;

    /** 产品名称 */
    private String productName;

    /** 计划数量 */
    private Integer planQuantity;

    /** 完成数量 */
    private Integer finishedQuantity;

    /** 当前状态（如：车缝中） */
    private String currentStatus;

    /** 创建时间 */
    private String createTime;
}