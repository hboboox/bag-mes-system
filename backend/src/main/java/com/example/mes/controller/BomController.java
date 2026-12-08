package com.example.mes.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.mes.entity.Bom;
import com.example.mes.service.BomService;
import com.example.mes.vo.BomNodeVO;
import com.example.mes.vo.MaterialRequirementVO;
import com.example.mes.vo.Result;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

/**
 * BOM 接口：单层查询、多级展开、物料需求计算。
 */
@RestController
@RequestMapping("/api/v1/boms")
@RequiredArgsConstructor
public class BomController {

    private final BomService bomService;

    /** 单层 BOM：?parentCode=G-001；不传返回全部行 */
    @GetMapping
    public Result<List<Bom>> list(@RequestParam(required = false) String parentCode) {
        return Result.success(bomService.listByParent(parentCode));
    }

    /** 多级展开：/api/v1/boms/F-001/tree */
    @GetMapping("/{productCode}/tree")
    public Result<BomNodeVO> tree(@PathVariable String productCode) {
        return Result.success(bomService.tree(productCode));
    }

    /** 物料需求：/api/v1/boms/F-001/requirements?quantity=500 */
    @GetMapping("/{productCode}/requirements")
    public Result<List<MaterialRequirementVO>> requirements(@PathVariable String productCode,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "生产数量至少为 1")
            @Max(value = 1_000_000, message = "生产数量不能超过 1000000") int quantity) {
        return Result.success(bomService.requirements(productCode, quantity));
    }
}
