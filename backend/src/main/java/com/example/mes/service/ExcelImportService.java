package com.example.mes.service;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mes.common.BusinessException;
import com.example.mes.common.ErrorCode;
import com.example.mes.common.QtyCalculator;
import com.example.mes.entity.Bom;
import com.example.mes.entity.Material;
import com.example.mes.mapper.BomMapper;
import com.example.mes.mapper.MaterialMapper;
import com.example.mes.vo.ImportResultVO;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 解析《箱包BOM与物料主数据模板.xlsx》并导入「物料主数据」「BOM清单」两张 Sheet。
 * <p>
 * 设计要点：
 * <ol>
 *   <li>按表头名称定位列（模板说明“列顺序不影响导入”），而不是写死列号。</li>
 *   <li>先全量校验、后写库：任一行出错即整体拒绝并返回所有错误行，事务内不产生半截数据。</li>
 *   <li>含损耗用量不信任 Excel 公式缓存值，后端用 BigDecimal 重新计算。</li>
 *   <li>按业务键 upsert：物料按 material_code，BOM 按 (parent_code, component_code)。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExcelImportService {

    public static final String SHEET_MATERIAL = "物料主数据";
    public static final String SHEET_BOM = "BOM清单";
    private static final Set<String> OPERATIONS = Set.of("裁料", "车缝", "总装", "包装");
    private static final int MAX_ERRORS = 50;

    private final MaterialMapper materialMapper;
    private final BomMapper bomMapper;
    private final DataFormatter formatter = new DataFormatter();

    @Transactional(rollbackFor = Exception.class)
    public ImportResultVO importWorkbook(InputStream in) {
        List<String> errors = new ArrayList<>();
        List<Material> materials;
        List<Bom> boms;
        try (Workbook wb = new XSSFWorkbook(in)) {
            materials = parseMaterials(requireSheet(wb, SHEET_MATERIAL), errors);
            Set<String> known = new HashSet<>();
            materials.forEach(m -> known.add(m.getMaterialCode()));
            materialMapper.selectList(null).forEach(m -> known.add(m.getMaterialCode()));
            boms = parseBoms(requireSheet(wb, SHEET_BOM), known, errors);
        } catch (IOException | org.apache.poi.EmptyFileException | org.apache.poi.UnsupportedFileFormatException
                | org.apache.poi.ooxml.POIXMLException e) {
            throw BusinessException.badRequest("无法读取 Excel 文件，请上传 .xlsx 格式模板");
        }
        if (!errors.isEmpty()) {
            List<String> shown = errors.size() > MAX_ERRORS ? errors.subList(0, MAX_ERRORS) : errors;
            throw new BusinessException(ErrorCode.UNPROCESSABLE,
                    "导入校验未通过（共 " + errors.size() + " 处）：" + String.join("；", shown));
        }

        ImportResultVO result = new ImportResultVO();
        for (Material m : materials) {
            Material existing = materialMapper.selectOne(
                    new LambdaQueryWrapper<Material>().eq(Material::getMaterialCode, m.getMaterialCode()));
            if (existing == null) {
                materialMapper.insert(m);
                result.setMaterialInserted(result.getMaterialInserted() + 1);
            } else {
                m.setId(existing.getId());
                materialMapper.updateById(m);
                result.setMaterialUpdated(result.getMaterialUpdated() + 1);
            }
        }
        for (Bom b : boms) {
            LambdaQueryWrapper<Bom> w = new LambdaQueryWrapper<Bom>().eq(Bom::getComponentCode, b.getComponentCode());
            if (b.getParentCode() == null) {
                w.isNull(Bom::getParentCode);
            } else {
                w.eq(Bom::getParentCode, b.getParentCode());
            }
            Bom existing = bomMapper.selectOne(w);
            if (existing == null) {
                bomMapper.insert(b);
                result.setBomInserted(result.getBomInserted() + 1);
            } else {
                b.setId(existing.getId());
                bomMapper.updateById(b);
                result.setBomUpdated(result.getBomUpdated() + 1);
            }
        }
        log.info("Excel 导入完成: {}", result);
        return result;
    }

    private List<Material> parseMaterials(Sheet sheet, List<String> errors) {
        Map<String, Integer> col = headerIndex(sheet, errors, "物料编码", "类别码", "物料类别", "物料名称", "规格型号",
                "计量单位", "供应方式", "默认损耗率", "备注");
        List<Material> list = new ArrayList<>();
        if (col == null) {
            return list;
        }
        Set<String> seen = new HashSet<>();
        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            String code = text(row, col.get("物料编码"));
            if (code == null) {
                continue;
            }
            String where = SHEET_MATERIAL + " 第" + (i + 1) + "行";
            Material m = new Material();
            m.setMaterialCode(code);
            m.setMaterialGroup(text(row, col.get("类别码")));
            m.setGroupName(text(row, col.get("物料类别")));
            m.setMaterialName(text(row, col.get("物料名称")));
            m.setSpecification(text(row, col.get("规格型号")));
            m.setBaseUom(text(row, col.get("计量单位")));
            m.setProcurementType(text(row, col.get("供应方式")));
            m.setLossRate(number(row, col.get("默认损耗率"), where + "「默认损耗率」", errors));
            m.setRemark(text(row, col.get("备注")));

            if (!code.matches("^(M\\d{2}|G|F)-\\d{3}$")) {
                errors.add(where + " 物料编码格式错误: " + code);
            } else if (!code.substring(0, code.indexOf('-')).equals(m.getMaterialGroup())) {
                errors.add(where + " 类别码与编码前缀不一致: " + code);
            }
            if (!seen.add(code)) {
                errors.add(where + " 物料编码重复: " + code);
            }
            if (m.getMaterialName() == null || m.getBaseUom() == null || m.getGroupName() == null) {
                errors.add(where + " 物料名称/物料类别/计量单位不能为空");
            }
            if (!"外购".equals(m.getProcurementType()) && !"自制".equals(m.getProcurementType())) {
                errors.add(where + " 供应方式只能是 外购/自制");
            }
            if (m.getLossRate() != null && (m.getLossRate().signum() < 0 || m.getLossRate().compareTo(BigDecimal.ONE) >= 0)) {
                errors.add(where + " 损耗率应为 [0,1) 的小数（0.08 表示 8%）");
            }
            list.add(m);
        }
        return list;
    }

    private List<Bom> parseBoms(Sheet sheet, Set<String> knownCodes, List<String> errors) {
        Map<String, Integer> col = headerIndex(sheet, errors, "层级", "父件编码", "子件编码", "单位用量", "损耗率",
                "装配工序", "备注");
        List<Bom> list = new ArrayList<>();
        if (col == null) {
            return list;
        }
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            String comp = text(row, col.get("子件编码"));
            if (comp == null) {
                continue;
            }
            String where = SHEET_BOM + " 第" + (i + 1) + "行";
            Bom b = new Bom();
            BigDecimal level = number(row, col.get("层级"), where + "「层级」", errors);
            b.setBomLevel(level == null ? null : level.intValue());
            b.setParentCode(text(row, col.get("父件编码")));
            b.setComponentCode(comp);
            b.setQtyPer(number(row, col.get("单位用量"), where + "「单位用量」", errors));
            BigDecimal loss = number(row, col.get("损耗率"), where + "「损耗率」", errors);
            b.setLossRate(loss == null ? BigDecimal.ZERO : loss);

            // 模板中「装配工序」列实际填写的是部位说明（如“侧袋”），不属于工序枚举时转入备注（ADR-005）
            String op = text(row, col.get("装配工序"));
            String remark = text(row, col.get("备注"));
            if (op != null && !OPERATIONS.contains(op)) {
                remark = remark == null ? op : op + "；" + remark;
                op = null;
            }
            b.setOperation(op);
            b.setRemark(remark);

            if (!knownCodes.contains(comp)) {
                errors.add(where + " 物料不存在: " + comp);
            }
            if (b.getParentCode() != null && !knownCodes.contains(b.getParentCode())) {
                errors.add(where + " 父件物料不存在: " + b.getParentCode());
            }
            if (b.getBomLevel() != null && (b.getBomLevel() == 0) != (b.getParentCode() == null)) {
                errors.add(where + " 层级与父件不一致：0 级必须无父件，非 0 级必须有父件");
            }
            if (b.getQtyPer() != null && b.getQtyPer().signum() <= 0) {
                errors.add(where + " 单位用量必须大于 0");
            }
            String key = b.getParentCode() + "->" + comp;
            if (seen.putIfAbsent(key, i + 1) != null) {
                errors.add(where + " 与第" + seen.get(key) + "行父子关系重复");
            }
            if (b.getQtyPer() != null) {
                b.setQtyWithLoss(QtyCalculator.withLoss(b.getQtyPer(), b.getLossRate()));
            }
            list.add(b);
        }
        return list;
    }

    private Sheet requireSheet(Workbook wb, String name) {
        Sheet s = wb.getSheet(name);
        if (s == null) {
            throw BusinessException.badRequest("模板缺少 Sheet「" + name + "」");
        }
        return s;
    }

    private Map<String, Integer> headerIndex(Sheet sheet, List<String> errors, String... required) {
        Row header = sheet.getRow(0);
        Map<String, Integer> idx = new HashMap<>();
        if (header != null) {
            for (Cell c : header) {
                String v = formatter.formatCellValue(c).trim();
                if (!v.isEmpty()) {
                    idx.putIfAbsent(v, c.getColumnIndex());
                }
            }
        }
        List<String> missing = new ArrayList<>();
        for (String r : required) {
            if (!idx.containsKey(r)) {
                missing.add(r);
            }
        }
        if (!missing.isEmpty()) {
            errors.add("Sheet「" + sheet.getSheetName() + "」缺少列: " + String.join("、", missing));
            return null;
        }
        return idx;
    }

    private String text(Row row, int col) {
        if (row == null) {
            return null;
        }
        Cell c = row.getCell(col);
        if (c == null) {
            return null;
        }
        String v = formatter.formatCellValue(c).trim();
        return v.isEmpty() ? null : v;
    }

    private BigDecimal number(Row row, int col, String where, List<String> errors) {
        if (row == null || row.getCell(col) == null) {
            return null;
        }
        Cell c = row.getCell(col);
        CellType type = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (type == CellType.BLANK) {
            return null;
        }
        if (type == CellType.NUMERIC) {
            // 先转字符串再构造，避免 0.08 变成 0.08000000000000000166
            return new BigDecimal(String.valueOf(c.getNumericCellValue()));
        }
        String v = formatter.formatCellValue(c).trim();
        try {
            return v.isEmpty() ? null : new BigDecimal(v);
        } catch (NumberFormatException e) {
            errors.add(where + " 必须为数值: " + v);
            return null;
        }
    }
}
