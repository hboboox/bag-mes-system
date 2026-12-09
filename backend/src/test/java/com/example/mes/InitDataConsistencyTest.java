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

    /** Excel 模板（F-001）67 条物料 / 41 条 BOM + 第四段 F-002/F-003 多产品 10 条物料 / 51 条 BOM。 */
    @Test
    void recordCountsMatchTemplate() {
        assertEquals(77L, materialMapper.selectCount(null));
        assertEquals(92L, bomMapper.selectCount(null));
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
    void threeFinishedProductsAreTheOnlyRoots() {
        List<Bom> roots = bomMapper.selectList(null).stream().filter(b -> b.getParentCode() == null).toList();
        assertEquals(List.of("F-001", "F-002", "F-003"), roots.stream().map(Bom::getComponentCode).sorted().toList());
        roots.forEach(r -> assertEquals(0, r.getBomLevel()));
    }
}
