
package com.example.mes.closedloop.vo;

import com.example.mes.service.BomService.BomLeafRequirement;
import java.math.BigDecimal;
import java.util.List;

public final class WorkOrderMaterials {
  private WorkOrderMaterials() {}

  public record Requirements(long workOrderId, String productCode, int quantity, List<BomLeafRequirement> requirements) {}

  public record KittingResult(long workOrderId, boolean kittingPassed, List<KittingItem> items) {}

  public record KittingItem(String materialCode, String materialName, BigDecimal requiredQty,
      BigDecimal availableQty, BigDecimal shortageQty) {}
}
