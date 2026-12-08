package com.example.mes.scheduling.entity;

import java.math.BigDecimal;

public class EquipmentOperationCapability {
  private Long equipmentId;
  private String operationCode;
  private BigDecimal speedFactor;

  public Long getEquipmentId() {
    return equipmentId;
  }

  public void setEquipmentId(Long equipmentId) {
    this.equipmentId = equipmentId;
  }

  public String getOperationCode() {
    return operationCode;
  }

  public void setOperationCode(String operationCode) {
    this.operationCode = operationCode;
  }

  public BigDecimal getSpeedFactor() {
    return speedFactor;
  }

  public void setSpeedFactor(BigDecimal speedFactor) {
    this.speedFactor = speedFactor;
  }
}
