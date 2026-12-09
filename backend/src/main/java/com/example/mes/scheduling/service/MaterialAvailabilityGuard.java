package com.example.mes.scheduling.service;

import java.util.Collection;

/**
 * 排产准入的物料复核扩展点（2026-12-09 新增，ADR-014）。
 * 实验三只检查 work_order.material_ready 标记；业务闭环模块实现本接口，按物料库存台账实时复核，
 * 防止库存盘点减少后仍凭旧的齐套标记排产。未提供实现时（纯实验三场景）不做额外检查。
 */
public interface MaterialAvailabilityGuard {
  /** 任一工单按实时库存缺料时抛出 409 BusinessException。 */
  void assertKitted(Collection<Long> workOrderIds);
}
