package com.example.mes.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * BOM 清单行，对应表 mes_bom。一行 = 一条父子关系。
 */
@Data
@TableName("mes_bom")
public class Bom {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 层级：0=成品，1=总装直接件，2=部件下物料 */
    private Integer bomLevel;

    /** 父件编码，根节点为 null */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String parentCode;

    /** 子件编码 */
    private String componentCode;

    /** 单位用量 */
    private BigDecimal qtyPer;

    /** 损耗率 */
    private BigDecimal lossRate;

    /** 含损耗用量 = ROUND(qtyPer * (1 + lossRate), 3) */
    private BigDecimal qtyWithLoss;

    /** 装配工序：裁料 / 车缝 / 总装 / 包装 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String operation;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updateTime;
}
