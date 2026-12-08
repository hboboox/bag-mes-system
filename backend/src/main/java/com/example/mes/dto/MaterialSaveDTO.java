package com.example.mes.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增 / 修改物料的请求体。校验规则来自模板「物料类别与编码规则」「MES导入字段对照」。
 */
@Data
public class MaterialSaveDTO {

    /** 编码规则：类别码（M01~M99 / G / F）+ "-" + 3 位流水号 */
    @NotBlank(message = "物料编码不能为空")
    @Pattern(regexp = "^(M\\d{2}|G|F)-\\d{3}$", message = "物料编码格式应为 类别码-3位流水号，如 M01-001、G-001")
    private String materialCode;

    @NotBlank(message = "类别码不能为空")
    @Pattern(regexp = "^(M\\d{2}|G|F)$", message = "类别码应为 M01~M99、G 或 F")
    private String materialGroup;

    @NotBlank(message = "物料类别不能为空")
    @Size(max = 32)
    private String groupName;

    @NotBlank(message = "物料名称不能为空")
    @Size(max = 64)
    private String materialName;

    @Size(max = 128)
    private String specification;

    @NotBlank(message = "计量单位不能为空")
    @Size(max = 8)
    private String baseUom;

    @NotBlank(message = "供应方式不能为空")
    @Pattern(regexp = "^(外购|自制)$", message = "供应方式只能是 外购 或 自制")
    private String procurementType;

    /** 小数存储：0.08 表示 8%，不要写成 8 */
    @NotNull(message = "损耗率不能为空")
    @DecimalMin(value = "0", message = "损耗率不能小于 0")
    @DecimalMax(value = "1", inclusive = false, message = "损耗率应小于 1（0.08 表示 8%）")
    private BigDecimal lossRate;

    @Size(max = 255)
    private String remark;
}
