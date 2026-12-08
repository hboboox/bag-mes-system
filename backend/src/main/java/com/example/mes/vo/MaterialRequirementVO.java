package com.example.mes.vo;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 物料需求（BOM 展开到外购叶子物料后的汇总投料量，已含各级损耗）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MaterialRequirementVO {

    private String materialCode;
    private String materialName;
    private String specification;
    private String baseUom;
    /** 生产 N 个成品需投料的数量，保留 3 位小数 */
    private BigDecimal requiredQty;
}
