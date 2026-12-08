package com.example.mes.vo;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * BOM 树节点（多级展开结果）。
 */
@Data
public class BomNodeVO {

    private String materialCode;
    private String materialName;
    private String specification;
    private String baseUom;
    private String procurementType;
    private Integer bomLevel;
    private BigDecimal qtyPer;
    private BigDecimal lossRate;
    private BigDecimal qtyWithLoss;
    private String operation;
    private String remark;
    private List<BomNodeVO> children = new ArrayList<>();
}
