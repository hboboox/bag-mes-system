
package com.example.mes.closedloop.service;

import com.example.mes.closedloop.dto.KittingRequest;
import com.example.mes.closedloop.mapper.WorkOrderMaterialsMapper;
import com.example.mes.closedloop.mapper.WorkOrderMaterialsMapper.OrderInput;
import com.example.mes.closedloop.vo.WorkOrderMaterials.KittingItem;
import com.example.mes.closedloop.vo.WorkOrderMaterials.KittingResult;
import com.example.mes.closedloop.vo.WorkOrderMaterials.Requirements;
import com.example.mes.mapper.MaterialStockMapper;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.service.BomService;
import com.example.mes.service.BomService.BomLeafRequirement;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkOrderMaterialsService {
  private final WorkOrderMaterialsMapper orders;
  private final BomService bom;
  private final MaterialStockMapper stocks;

  public WorkOrderMaterialsService(WorkOrderMaterialsMapper orders, BomService bom, MaterialStockMapper stocks) {
    this.orders = orders;
    this.bom = bom;
    this.stocks = stocks;
  }

  @Transactional(readOnly = true)
  public Requirements requirements(long id) {
    return requirements(orders.find(id));
  }

  @Transactional
  public KittingResult check(long id, KittingRequest request) {
    Map<String, BigDecimal> snapshot = new HashMap<>();
    boolean useLedger = request == null || request.availableStocks() == null;
    if (!useLedger) {
      for (KittingRequest.Stock entry : request.availableStocks()) {
        String code = stockCode(entry.materialCode());
        if (snapshot.putIfAbsent(code, entry.availableQty()) != null) {
          throw BusinessException.invalid("可用库存清单包含重复物料：" + code);
        }
      }
    }

    Requirements requirements = requirements(orders.lock(id));
    if (useLedger) {
      List<String> codes = requirements.requirements().stream().map(BomLeafRequirement::materialCode).toList();
      if (!codes.isEmpty()) {
        stocks.findByCodes(codes).forEach(s -> snapshot.put(stockCode(s.getMaterialCode()), s.getStockQty()));
      }
    }
    List<KittingItem> items = requirements.requirements().stream()
        .filter(leaf -> "外购".equals(leaf.procurementType()))
        .map(leaf -> compare(leaf, snapshot.getOrDefault(stockCode(leaf.materialCode()), BigDecimal.ZERO)))
        .toList();
    if (items.isEmpty()) {
      throw BusinessException.conflict("该工单的 BOM 没有可核对的外购叶子物料");
    }
    boolean passed = items.stream().allMatch(item -> item.shortageQty().signum() == 0);
    orders.updateMaterialReady(id, passed);
    return new KittingResult(id, passed, items);
  }

  private Requirements requirements(OrderInput order) {
    if (order == null) {
      throw BusinessException.notFound("工单");
    }
    if (order.productCode() == null || order.productCode().isBlank()) {
      throw BusinessException.conflict("工单尚未维护产品编码");
    }
    try {
      return new Requirements(order.id(), order.productCode(), order.quantity(),
          bom.leafRequirements(order.productCode(), order.quantity()));
    } catch (com.example.mes.common.BusinessException error) {
      throw BusinessException.conflict(error.getMessage());
    }
  }

  private static String stockCode(String code) {
    return code.strip().toUpperCase(Locale.ROOT);
  }

  private static KittingItem compare(BomLeafRequirement leaf, BigDecimal available) {
    BigDecimal shortage = leaf.requiredQty().subtract(available).max(BigDecimal.ZERO);
    return new KittingItem(leaf.materialCode(), leaf.materialName(), leaf.requiredQty(), available, shortage);
  }
}
