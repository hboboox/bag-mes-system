package com.example.mes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.example.mes.common.QtyCalculator;
import com.example.mes.entity.Bom;
import com.example.mes.entity.Material;
import com.example.mes.mapper.BomMapper;
import com.example.mes.mapper.MaterialMapper;

/**
 * 校验 db/02_schema_material_bom.sql + db/04_data_seed.sql 中的物料/BOM 与 Excel 模板约定一致。
 */
@SpringBootTest
@ActiveProfiles("test")
class InitDataConsistencyTest {

    @Autowired
    private MaterialMapper materialMapper;
    @Autowired
    private BomMapper bomMapper;

    @Test
    void recordCountsMatchTemplate() {
        assertEquals(67L, materialMapper.selectCount(null));
        assertEquals(41L, bomMapper.selectCount(null));
    }

    @Test
    void everyBomComponentExistsInMaterialMaster() {
        Set<String> codes = materialMapper.selectList(null).stream().map(Material::getMaterialCode).collect(Collectors.toSet());
        for (Bom b : bomMapper.selectList(null)) {
            assertTrue(codes.contains(b.getComponentCode()), "物料不存在: " + b.getComponentCode());
            if (b.getParentCode() != null) {
                assertTrue(codes.contains(b.getParentCode()), "父件不存在: " + b.getParentCode());
            }
        }
    }

    @Test
    void qtyWithLossEqualsRoundedFormula() {
        List<Bom> boms = bomMapper.selectList(null);
        for (Bom b : boms) {
            BigDecimal expected = QtyCalculator.withLoss(b.getQtyPer(), b.getLossRate());
            assertEquals(0, expected.compareTo(b.getQtyWithLoss()),
                    () -> b.getParentCode() + "->" + b.getComponentCode() + " 含损耗用量错误");
            assertEquals(3, b.getQtyWithLoss().scale());
        }
    }

    @Test
    void levelZeroIsTheOnlyRoot() {
        List<Bom> roots = bomMapper.selectList(null).stream().filter(b -> b.getParentCode() == null).toList();
        assertEquals(1, roots.size());
        assertEquals("F-001", roots.get(0).getComponentCode());
        assertEquals(0, roots.get(0).getBomLevel());
    }
}
