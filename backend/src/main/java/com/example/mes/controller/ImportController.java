package com.example.mes.controller;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.mes.common.BusinessException;
import com.example.mes.service.ExcelImportService;
import com.example.mes.vo.ImportResultVO;
import com.example.mes.vo.Result;

import lombok.RequiredArgsConstructor;

/**
 * Excel 模板导入接口（物料主数据 + BOM 清单）。
 */
@RestController
@RequestMapping("/api/v1/imports")
@RequiredArgsConstructor
public class ImportController {

    private final ExcelImportService excelImportService;

    /** multipart/form-data，字段名 file，仅支持 .xlsx */
    @PostMapping("/bom-material")
    public Result<ImportResultVO> importBomMaterial(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw BusinessException.badRequest("上传文件为空");
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase().endsWith(".xlsx")) {
            throw BusinessException.badRequest("仅支持 .xlsx 格式");
        }
        try (InputStream in = file.getInputStream()) {
            return Result.success("导入成功", excelImportService.importWorkbook(in));
        }
    }
}
