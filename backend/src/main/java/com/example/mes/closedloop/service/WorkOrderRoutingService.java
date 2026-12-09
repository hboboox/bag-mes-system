package com.example.mes.closedloop.service;

import com.example.mes.closedloop.dto.StandardWorkOrderRequest;
import com.example.mes.closedloop.mapper.WorkOrderRoutingMapper;
import com.example.mes.closedloop.vo.WorkOrderMaterials.KittingResult;
import com.example.mes.closedloop.vo.WorkOrderRouting.Routing;
import com.example.mes.closedloop.vo.WorkOrderRouting.Step;
import com.example.mes.entity.Material;
import com.example.mes.scheduling.entity.Operation;
import com.example.mes.scheduling.entity.WorkOrder;
import com.example.mes.scheduling.exception.BusinessException;
import com.example.mes.scheduling.mapper.OperationMapper;
import com.example.mes.scheduling.mapper.WorkOrderMapper;
import com.example.mes.service.MaterialService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 新建工单并初始化标准工艺路线；查询工单工艺路线及每道工序的排产/派工状态。
 * 工序写入复用实验三 OperationMapper，链式前驱规则与 OperationServiceImpl 一致（序号连续、前驱为上一道）。
 */
@Service
public class WorkOrderRoutingService {

  /** 箱包标准 6 道串行工序；单件标准工时（分钟）与演示种子数据一致（DEMO-BAG-001：120 件 × 单件工时 = 整批工时）。 */
  public record StandardOperation(String code, String name, BigDecimal unitMinutes) {}

  public static final List<StandardOperation> STANDARD_ROUTE = List.of(
      new StandardOperation("CUT", "裁剪", new BigDecimal("0.750")),
      new StandardOperation("SEW", "缝纫", new BigDecimal("1.500")),
      new StandardOperation("GLUE", "粘合", new BigDecimal("0.500")),
      new StandardOperation("ASSEMBLE", "装配", new BigDecimal("0.625")),
      new StandardOperation("QC", "质检", new BigDecimal("0.375")),
      new StandardOperation("PACK", "包装", new BigDecimal("0.250")));

  private final WorkOrderMapper orders;
  private final OperationMapper operations;
  private final WorkOrderRoutingMapper routing;
  private final MaterialService materials;
  private final WorkOrderMaterialsService kitting;

  public WorkOrderRoutingService(WorkOrderMapper orders, OperationMapper operations,
      WorkOrderRoutingMapper routing, MaterialService materials, WorkOrderMaterialsService kitting) {
    this.orders = orders;
    this.operations = operations;
    this.routing = routing;
    this.materials = materials;
    this.kitting = kitting;
  }

  @Transactional
  public Routing create(StandardWorkOrderRequest r) {
    String orderNo = r.orderNo().toUpperCase(Locale.ROOT);
    String productCode = r.productCode().toUpperCase(Locale.ROOT);
    Material product = materials.findByCode(productCode);
    if (product == null) throw BusinessException.invalid("产品编码不存在：" + productCode);
    if (routing.countBomChildren(productCode) == 0)
      throw BusinessException.conflict("产品 " + productCode + " 尚未维护 BOM，无法做齐套校验");
    if (routing.countOrderNo(orderNo) > 0) throw BusinessException.conflict("工单号已存在：" + orderNo);

    WorkOrder w = new WorkOrder();
    w.setOrderNo(orderNo);
    w.setProductName(r.productName() == null || r.productName().isBlank()
        ? product.getMaterialName() : r.productName().trim());
    w.setProductCode(productCode);
    w.setQuantity(r.quantity());
    w.setPriority(r.priority());
    w.setDueDate(r.dueDate().truncatedTo(ChronoUnit.SECONDS));
    w.setMaterialReady(false);
    w.setStatus("RELEASED");
    orders.insert(w);

    Long predecessor = null;
    int seq = 1;
    BigDecimal qty = BigDecimal.valueOf(r.quantity());
    for (StandardOperation std : STANDARD_ROUTE) {
      Operation o = new Operation();
      o.setWorkOrderId(w.getId());
      o.setOperationCode(std.code());
      o.setOperationName(std.name());
      o.setSequenceNo(seq++);
      o.setStandardProcessingTime(std.unitMinutes().multiply(qty).setScale(3, RoundingMode.HALF_UP));
      o.setPredecessorOperationId(predecessor);
      o.setRequiredSkillCode(std.code());
      operations.insert(o);
      predecessor = o.getId();
    }
    // 建单即按库存台账自动做一次齐套校验（ADR-014）：库存足够 → material_ready=true，可直接排产；
    // 不足 → 保持 false，并在返回体 kitting.items 中带出缺料项。校验只比对不扣减库存。
    KittingResult kit = kitting.check(w.getId(), null);
    Routing created = routing(w.getId());
    return new Routing(created.workOrder(), created.steps(), kit);
  }

  @Transactional(readOnly = true)
  public Routing routing(long workOrderId) {
    WorkOrder w = orders.findById(workOrderId);
    if (w == null) throw BusinessException.notFound("工单");
    List<Operation> route = operations.findByWorkOrderId(workOrderId);

    Map<Long, WorkOrderRoutingMapper.DispatchState> latest = new HashMap<>();
    routing.dispatches(workOrderId).forEach(d -> latest.put(d.operationId(), d));
    Set<Long> scheduled = new HashSet<>(routing.scheduledOperationIds(workOrderId));
    Map<Long, String> names = new HashMap<>();
    route.forEach(o -> names.put(o.getId(), o.getOperationName()));

    BigDecimal qty = BigDecimal.valueOf(Math.max(w.getQuantity(), 1));
    List<Step> steps = new ArrayList<>();
    for (Operation o : route) {
      var d = latest.get(o.getId());
      String status = d != null ? d.status() : scheduled.contains(o.getId()) ? "SCHEDULED" : "NOT_SCHEDULED";
      steps.add(new Step(o.getId(), o.getSequenceNo(), o.getOperationCode(), o.getOperationName(),
          o.getStandardProcessingTime(),
          o.getStandardProcessingTime().divide(qty, 3, RoundingMode.HALF_UP),
          o.getPredecessorOperationId(),
          o.getPredecessorOperationId() == null ? null : names.get(o.getPredecessorOperationId()),
          o.getRequiredSkillCode(), status, d == null ? null : d.dispatchNo()));
    }
    return new Routing(w, steps, null);
  }
}
