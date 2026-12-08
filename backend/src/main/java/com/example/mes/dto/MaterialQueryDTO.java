package com.example.mes.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 物料分页查询条件（GET 查询参数绑定）。
 */
@Data
public class MaterialQueryDTO {

    /** 关键字：匹配物料编码 / 名称 / 规格 */
    private String keyword;

    /** 类别码，如 M01 */
    private String materialGroup;

    /** 供应方式：外购 / 自制 */
    private String procurementType;

    @Min(value = 1, message = "页码从 1 开始")
    private long page = 1;

    @Min(value = 1, message = "每页条数至少为 1")
    @Max(value = 500, message = "每页条数不能超过 500")
    private long size = 20;
}
