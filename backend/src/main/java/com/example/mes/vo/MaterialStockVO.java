package com.example.mes.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/** 物料当前库存（mes_material_stock + 物料名称/单位）。 */
@Data
public class MaterialStockVO {
    private String materialCode;
    private String materialName;
    private String baseUom;
    private BigDecimal stockQty;
    /** 最近一次变动量：入库为正数，盘点调整为调整后减调整前 */
    private BigDecimal lastChange;
    private String lastRemark;
    private LocalDateTime updateTime;
    /** 仅库存变动接口返回：本次变动后因缺料被降级为未齐套的工单号 */
    private List<String> downgradedOrders;
}
