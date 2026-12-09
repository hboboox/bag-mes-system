package com.example.mes.closedloop.service;

import com.example.mes.closedloop.mapper.WorkOrderMaterialsMapper;
import com.example.mes.closedloop.mapper.WorkOrderMaterialsMapper.OrderInput;
import com.example.mes.closedloop.vo.WorkOrderMaterials.KittingItem;
import com.example.mes.mapper.MaterialStockMapper;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.service.MaterialAvailabilityGuard;
import com.example.mes.service.BomService;
import com.example.mes.service.BomService.BomLeafRequirement;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按物料库存台账（mes_material_stock）实时核对工单外购叶子物料（ADR-014）：
 * <ol>
 *   <li>排产提交 / 执行准入：实现 {@link MaterialAvailabilityGuard}，缺料直接 409，不再只信 material_ready 旧标记；</li>
 *   <li>库存变动后：复核已齐套但未排产的工单，缺料的降级为 material_ready=false（只降级，不自动升级）；</li>
 *   <li>新建带工艺路线的工单：库存已足够时直接完成首次齐套。</li>
 * </ol>
 * 与 {@link WorkOrderMaterialsService#check} 使用同一需求口径：含损耗需求、只核对外购叶子物料、不扣减库存。
 */
@Service
public class MaterialAvailabilityService implements MaterialAvailabilityGuard {
  private final WorkOrderMaterialsMapper orders;
  private final BomService bom;
  private final MaterialStockMapper stocks;

  public MaterialAvailabilityService(WorkOrderMaterialsMapper orders, BomService bom, MaterialStockMapper stocks) {
    this.orders = orders;
    this.bom = bom;
    this.stocks = stocks;
  }

  @Override
  @Transactional(readOnly = true)
  public void assertKitted(Collection<Long> workOrderIds) {
    for (Long id : workOrderIds) {
      OrderInput order = orders.find(id);
      if (order == null || order.productCode() == null || order.productCode().isBlank()) {
        continue; // 实验二/三存量工单没有产品编码，无法展开 BOM，沿用 material_ready 标记
      }
      List<KittingItem> short_ = shortages(order.productCode(), order.quantity());
      if (!short_.isEmpty()) {
        throw BusinessException.conflict("工单" + orders.orderNo(id) + "按实时库存缺料" + short_.size() + "项（"
            + describe(short_) + "），请先入库并重新齐套校验");
      }
    }
  }

  /** 库存变动后复核；返回被降级为缺料的工单号。 */
  @Transactional
  public List<String> revalidateReadyOrders() {
    List<String> downgraded = new ArrayList<>();
    Map<String, List<KittingItem>> cache = new HashMap<>();
    for (var order : orders.lockReadyUnscheduled()) {
      var short_ = cache.computeIfAbsent(order.productCode() + "#" + order.quantity(),
          k -> shortages(order.productCode(), order.quantity()));
      if (!short_.isEmpty()) {
        orders.updateMaterialReady(order.id(), false);
        downgraded.add(order.orderNo());
      }
    }
    return downgraded;
  }

  /** 缺料明细（只含缺口 &gt; 0 的外购叶子物料）。 */
  public List<KittingItem> shortages(String productCode, int quantity) {
    List<BomLeafRequirement> leaves;
    try {
      leaves = bom.leafRequirements(productCode, quantity);
    } catch (com.example.mes.common.BusinessException error) {
      throw BusinessException.conflict(error.getMessage());
    }
    List<BomLeafRequirement> purchased = leaves.stream().filter(l -> "外购".equals(l.procurementType())).toList();
    if (purchased.isEmpty()) return List.of();
    Map<String, BigDecimal> ledger = new HashMap<>();
    stocks.findByCodes(purchased.stream().map(BomLeafRequirement::materialCode).toList())
        .forEach(s -> ledger.put(s.getMaterialCode().toUpperCase(Locale.ROOT), s.getStockQty()));
    List<KittingItem> result = new ArrayList<>();
    for (var leaf : purchased) {
      BigDecimal available = ledger.getOrDefault(leaf.materialCode().toUpperCase(Locale.ROOT), BigDecimal.ZERO);
      BigDecimal gap = leaf.requiredQty().subtract(available);
      if (gap.signum() > 0) {
        result.add(new KittingItem(leaf.materialCode(), leaf.materialName(), leaf.requiredQty(), available, gap));
      }
    }
    return result;
  }

  private static String describe(List<KittingItem> items) {
    String head = items.stream().limit(3)
        .map(i -> i.materialCode() + " 缺 " + i.shortageQty().stripTrailingZeros().toPlainString())
        .collect(Collectors.joining("，"));
    return items.size() > 3 ? head + " 等" : head;
  }
}
