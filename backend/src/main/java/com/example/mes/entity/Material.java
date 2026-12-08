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
 * 物料主数据，对应表 mes_material。字段名对齐「MES导入字段对照」。
 */
@Data
@TableName("mes_material")
public class Material {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 物料编码（唯一） */
    private String materialCode;

    /** 类别码 M01~M11 / G / F */
    private String materialGroup;

    /** 物料类别中文名 */
    private String groupName;

    /** 物料名称 */
    private String materialName;

    /** 规格型号 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String specification;

    /** 基本计量单位 */
    private String baseUom;

    /** 供应方式：外购 / 自制 */
    private String procurementType;

    /** 默认损耗率（0.08 = 8%） */
    private BigDecimal lossRate;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 由数据库默认值维护 */
    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updateTime;
}
