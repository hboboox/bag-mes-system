package com.example.mes.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.mes.common.BusinessException;
import com.example.mes.common.QtyCalculator;
import com.example.mes.entity.Bom;
import com.example.mes.entity.Material;
import com.example.mes.mapper.BomMapper;
import com.example.mes.mapper.MaterialMapper;
import com.example.mes.vo.BomNodeVO;
import com.example.mes.vo.MaterialRequirementVO;

import lombok.RequiredArgsConstructor;

/**
 * BOM 服务：单层查询、多级展开、物料需求计算。
 */
@Service
@RequiredArgsConstructor
public class BomService {

    /** BOM 最大展开深度，防止脏数据成环导致栈溢出 */
    private static final int MAX_DEPTH = 10;

    private final BomMapper bomMapper;
    private final MaterialMapper materialMapper;

    /** 单层查询；parentCode 为空时返回全部 */
    public List<Bom> listByParent(String parentCode) {
        return bomMapper.selectList(new LambdaQueryWrapper<Bom>()
                .eq(StringUtils.hasText(parentCode), Bom::getParentCode, parentCode)
                .orderByAsc(Bom::getBomLevel).orderByAsc(Bom::getId));
    }

    /** 以成品/半成品编码为根，多级展开 BOM 树 */
    public BomNodeVO tree(String rootCode) {
        Map<String, Material> materials = loadMaterials();
        Material root = materials.get(rootCode);
        if (root == null) {
            throw BusinessException.notFound("物料不存在: " + rootCode);
        }
        Map<String, List<Bom>> byParent = loadByParent();
        if (!byParent.containsKey(rootCode)) {
            throw BusinessException.notFound("物料 " + rootCode + " 没有维护 BOM");
        }
        BomNodeVO node = toNode(root, null);
        fill(node, byParent, materials, new HashSet<>(), 0);
        return node;
    }


    /** 兼容旧接口，只返回含损耗的投料量。 */
    public List<MaterialRequirementVO> requirements(String productCode, int quantity) {
        return leafRequirements(productCode, quantity).stream()
                .map(row -> new MaterialRequirementVO(row.materialCode(), row.materialName(),
                        row.specification(), row.baseUom(), row.requiredQty()))
                .toList();
    }

    /** 净用量与含损耗用量分别沿每条 BOM 路径相乘，汇总同一叶料后再舍入。 */
    public List<BomLeafRequirement> leafRequirements(String productCode, int quantity) {
        Map<String, BomLeafRequirement> leaves = new LinkedHashMap<>();
        BigDecimal orderQty = BigDecimal.valueOf(quantity);
        explode(tree(productCode), orderQty, orderQty, leaves);
        return leaves.values().stream()
                .sorted(Comparator.comparing(BomLeafRequirement::materialCode))
                .map(row -> row.withRoundedRequirement())
                .toList();
    }

    private void explode(BomNodeVO node, BigDecimal netQty, BigDecimal requiredQty,
            Map<String, BomLeafRequirement> leaves) {
        if (node.getChildren().isEmpty()) {
            var leaf = new BomLeafRequirement(node.getMaterialCode(), node.getMaterialName(),
                    node.getSpecification(), node.getBaseUom(), node.getProcurementType(), netQty, requiredQty);
            leaves.merge(node.getMaterialCode(), leaf, BomLeafRequirement::add);
            return;
        }
        for (BomNodeVO child : node.getChildren()) {
            explode(child, netQty.multiply(child.getQtyPer()), requiredQty.multiply(child.getQtyWithLoss()), leaves);
        }
    }

    public record BomLeafRequirement(String materialCode, String materialName, String specification,
            String baseUom, String procurementType, BigDecimal netQty, BigDecimal requiredQty) {

        private BomLeafRequirement add(BomLeafRequirement other) {
            return new BomLeafRequirement(materialCode, materialName, specification, baseUom, procurementType,
                    netQty.add(other.netQty), requiredQty.add(other.requiredQty));
        }

        private BomLeafRequirement withRoundedRequirement() {
            return new BomLeafRequirement(materialCode, materialName, specification, baseUom, procurementType,
                    netQty, requiredQty.setScale(QtyCalculator.QTY_SCALE, RoundingMode.HALF_UP));
        }
    }

    private void fill(BomNodeVO node, Map<String, List<Bom>> byParent, Map<String, Material> materials,
            Set<String> path, int depth) {
        if (depth > MAX_DEPTH || !path.add(node.getMaterialCode())) {
            throw BusinessException.conflict("BOM 存在循环引用或层级过深: " + node.getMaterialCode());
        }
        for (Bom b : byParent.getOrDefault(node.getMaterialCode(), List.of())) {
            Material m = materials.get(b.getComponentCode());
            if (m == null) {
                throw BusinessException.conflict("BOM 子件在物料主数据中不存在: " + b.getComponentCode());
            }
            BomNodeVO child = toNode(m, b);
            node.getChildren().add(child);
            fill(child, byParent, materials, path, depth + 1);
        }
        path.remove(node.getMaterialCode());
    }

    private Map<String, Material> loadMaterials() {
        return materialMapper.selectList(null).stream()
                .collect(Collectors.toMap(Material::getMaterialCode, Function.identity()));
    }

    private Map<String, List<Bom>> loadByParent() {
        return bomMapper.selectList(new LambdaQueryWrapper<Bom>().isNotNull(Bom::getParentCode)).stream()
                .sorted(Comparator.comparing(Bom::getId))
                .collect(Collectors.groupingBy(Bom::getParentCode, LinkedHashMap::new, Collectors.toCollection(ArrayList::new)));
    }

    private BomNodeVO toNode(Material m, Bom b) {
        BomNodeVO n = new BomNodeVO();
        n.setMaterialCode(m.getMaterialCode());
        n.setMaterialName(m.getMaterialName());
        n.setSpecification(m.getSpecification());
        n.setBaseUom(m.getBaseUom());
        n.setProcurementType(m.getProcurementType());
        if (b != null) {
            n.setBomLevel(b.getBomLevel());
            n.setQtyPer(b.getQtyPer());
            n.setLossRate(b.getLossRate());
            n.setQtyWithLoss(b.getQtyWithLoss());
            n.setOperation(b.getOperation());
            n.setRemark(b.getRemark());
        } else {
            n.setBomLevel(0);
        }
        return n;
    }
}
