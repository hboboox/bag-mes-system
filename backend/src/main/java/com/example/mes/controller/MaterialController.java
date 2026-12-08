package com.example.mes.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mes.dto.MaterialQueryDTO;
import com.example.mes.dto.MaterialSaveDTO;
import com.example.mes.entity.Material;
import com.example.mes.service.MaterialService;
import com.example.mes.vo.PageVO;
import com.example.mes.vo.Result;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 物料主数据接口。
 */
@RestController
@RequestMapping("/api/v1/materials")
@RequiredArgsConstructor
public class MaterialController {

    private final MaterialService materialService;

    /** 分页查询：?keyword=&materialGroup=&procurementType=&page=1&size=20 */
    @GetMapping
    public Result<PageVO<Material>> page(@Valid MaterialQueryDTO query) {
        return Result.success(materialService.page(query));
    }

    @GetMapping("/{materialCode}")
    public Result<Material> get(@PathVariable String materialCode) {
        return Result.success(materialService.getByCode(materialCode));
    }

    @PostMapping
    public Result<Material> create(@Valid @RequestBody MaterialSaveDTO dto) {
        return Result.success("新增成功", materialService.create(dto));
    }

    @PutMapping("/{materialCode}")
    public Result<Material> update(@PathVariable String materialCode, @Valid @RequestBody MaterialSaveDTO dto) {
        return Result.success("修改成功", materialService.update(materialCode, dto));
    }

    @DeleteMapping("/{materialCode}")
    public Result<Void> delete(@PathVariable String materialCode) {
        materialService.delete(materialCode);
        return Result.success("删除成功", null);
    }
}
