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

    /**
     * 物料需求：生产 quantity 个 productCode，展开到无下级 BOM 的物料，汇总投料量。
     * 每一级都按含损耗用量相乘（半成品损耗意味着要多做半成品，从而多耗原料）。
     */
    public List<MaterialRequirementVO> requirements(String productCode, int quantity) {
        BomNodeVO root = tree(productCode);
        Map<String, BigDecimal> acc = new LinkedHashMap<>();
        Map<String, BomNodeVO> leafInfo = new LinkedHashMap<>();
        explode(root, BigDecimal.valueOf(quantity), acc, leafInfo, true);
        return acc.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> {
                    BomNodeVO n = leafInfo.get(e.getKey());
                    return new MaterialRequirementVO(n.getMaterialCode(), n.getMaterialName(), n.getSpecification(),
                            n.getBaseUom(), e.getValue().setScale(QtyCalculator.QTY_SCALE, RoundingMode.HALF_UP));
                })
                .toList();
    }

    private void explode(BomNodeVO node, BigDecimal multiplier, Map<String, BigDecimal> acc,
            Map<String, BomNodeVO> leafInfo, boolean isRoot) {
        BigDecimal qty = isRoot ? multiplier : multiplier.multiply(node.getQtyWithLoss());
        if (node.getChildren().isEmpty()) {
            acc.merge(node.getMaterialCode(), qty, BigDecimal::add);
            leafInfo.putIfAbsent(node.getMaterialCode(), node);
            return;
        }
        for (BomNodeVO child : node.getChildren()) {
            explode(child, qty, acc, leafInfo, false);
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
