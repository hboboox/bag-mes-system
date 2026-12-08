package com.example.mes.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mes.common.BusinessException;
import com.example.mes.entity.Bom;
import com.example.mes.mapper.BomMapper;
import com.example.mes.vo.ImportResultVO;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ExcelImportServiceTest {

    @Autowired
    private ExcelImportService service;
    @Autowired
    private BomMapper bomMapper;

    private static final Object[] MATERIAL_HEADER = {"物料编码", "类别码", "物料类别", "物料名称", "规格型号", "计量单位", "供应方式", "默认损耗率", "备注"};
    private static final Object[] BOM_HEADER = {"层级", "父件编码", "父件名称", "子件编码", "子件名称", "规格型号", "计量单位", "单位用量", "损耗率", "含损耗用量", "装配工序", "备注"};

    @Test
    void importsNewAndUpdatesExisting() throws IOException {
        byte[] xlsx = workbook(
                new Object[][] {
                        MATERIAL_HEADER,
                        {"M01-009", "M01", "面料", "测试面料", "幅宽1.5m", "米", "外购", 0.08, null},
                        {"M01-001", "M01", "面料", "涤纶牛津布600D", "600D/PVC涂层/幅宽1.5m", "米", "外购", 0.08, "主料（更新）"},
                },
                new Object[][] {
                        BOM_HEADER,
                        {2, "G-001", "前幅组件", "M01-009", "测试面料", null, "米", 0.25, 0.05, null, "车缝", null},
                        {2, "G-001", "前幅组件", "M01-001", "涤纶牛津布600D", null, "米", 0.4, 0.08, null, "主袋", null},
                });
        ImportResultVO r = service.importWorkbook(new ByteArrayInputStream(xlsx));
        assertEquals(1, r.getMaterialInserted());
        assertEquals(1, r.getMaterialUpdated());
        assertEquals(1, r.getBomInserted());
        assertEquals(1, r.getBomUpdated());

        Bom added = bomMapper.selectOne(new LambdaQueryWrapper<Bom>().eq(Bom::getParentCode, "G-001").eq(Bom::getComponentCode, "M01-009"));
        assertEquals(0, new BigDecimal("0.263").compareTo(added.getQtyWithLoss()));
        assertEquals("车缝", added.getOperation());

        Bom updated = bomMapper.selectOne(new LambdaQueryWrapper<Bom>().eq(Bom::getParentCode, "G-001").eq(Bom::getComponentCode, "M01-001"));
        assertEquals(0, new BigDecimal("0.432").compareTo(updated.getQtyWithLoss()));
        assertNull(updated.getOperation(), "非工序枚举值不应写入 operation");
        assertEquals("主袋", updated.getRemark());
    }

    @Test
    void rejectsUnknownComponentWithoutPartialWrite() throws IOException {
        long before = bomMapper.selectCount(null);
        byte[] xlsx = workbook(
                new Object[][] {MATERIAL_HEADER},
                new Object[][] {
                        BOM_HEADER,
                        {2, "G-001", "前幅组件", "M99-001", "不存在", null, "米", 1, 0, null, null, null},
                });
        BusinessException e = assertThrows(BusinessException.class, () -> service.importWorkbook(new ByteArrayInputStream(xlsx)));
        assertEquals(422, e.getCode());
        assertTrue(e.getMessage().contains("物料不存在: M99-001"));
        assertEquals(before, bomMapper.selectCount(null));
    }

    @Test
    void rejectsMissingSheet() throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            wb.createSheet("其他");
            wb.write(out);
            BusinessException e = assertThrows(BusinessException.class,
                    () -> service.importWorkbook(new ByteArrayInputStream(out.toByteArray())));
            assertEquals(400, e.getCode());
        }
    }

    @Test
    void rejectsNonExcel() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.importWorkbook(new ByteArrayInputStream("not excel".getBytes())));
        assertEquals(400, e.getCode());
    }

    private byte[] workbook(Object[][] materials, Object[][] boms) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            fill(wb.createSheet(ExcelImportService.SHEET_MATERIAL), materials);
            fill(wb.createSheet(ExcelImportService.SHEET_BOM), boms);
            wb.write(out);
            return out.toByteArray();
        }
    }

    private void fill(Sheet sheet, Object[][] rows) {
        for (int i = 0; i < rows.length; i++) {
            Row row = sheet.createRow(i);
            for (int j = 0; j < rows[i].length; j++) {
                Object v = rows[i][j];
                if (v instanceof Number n) {
                    row.createCell(j).setCellValue(n.doubleValue());
                } else if (v != null) {
                    row.createCell(j).setCellValue(v.toString());
                }
            }
        }
    }
}
