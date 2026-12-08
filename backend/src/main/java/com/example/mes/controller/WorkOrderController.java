
package com.example.mes.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mes.dto.WorkOrderDetailDTO;
import com.example.mes.vo.Result;

/**
 * 工单控制器
 * 定义接口的主体
 */
@RestController
@RequestMapping("/api/v1/work-orders")
public class WorkOrderController {

    /**
     * 根据工单号查询工单详情（模拟数据，未连接真实数据库）
     *
     * @param workOrderNo 工单号（路径参数）
     * @return 统一响应 Result<WorkOrderDetailDTO>
     */
    @GetMapping("/{workOrderNo}")
    public Result<WorkOrderDetailDTO> getWorkOrder(@PathVariable String workOrderNo) {
        // 【模拟场景】假设工单号为 WO20260830001 时返回有效数据
        if ("WO20260830001".equals(workOrderNo)) {
            // 构建返回的 DTO 对象
            WorkOrderDetailDTO dto = new WorkOrderDetailDTO();
            dto.setWorkOrderNo(workOrderNo);
            dto.setProductName("商务双肩背包");
            dto.setPlanQuantity(500);
            dto.setFinishedQuantity(320);
            dto.setCurrentStatus("车缝中");
            dto.setCreateTime("2026-08-30 10:00:00");

            // 返回成功响应，data 为 dto 对象
            return Result.success(dto);
        }

        // 工单不存在（模拟）
        return Result.error(404, "工单不存在");
    }
}