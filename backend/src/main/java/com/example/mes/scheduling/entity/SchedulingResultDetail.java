package com.example.mes.scheduling.entity;

import java.time.LocalDateTime;

public class SchedulingResultDetail {
  private Long id;
  private Long resultId;
  private Long workOrderId;
  private Long operationId;
  private Long equipmentId;
  private Long workerId;
  private LocalDateTime startTime;
  private LocalDateTime endTime;
  private String schedulingStatus;
  private String conflictReason;
  private String allocationReason;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getResultId() {
    return resultId;
  }

  public void setResultId(Long resultId) {
    this.resultId = resultId;
  }

  public Long getWorkOrderId() {
    return workOrderId;
  }

  public void setWorkOrderId(Long workOrderId) {
    this.workOrderId = workOrderId;
  }

  public Long getOperationId() {
    return operationId;
  }

  public void setOperationId(Long operationId) {
    this.operationId = operationId;
  }

  public Long getEquipmentId() {
    return equipmentId;
  }

  public void setEquipmentId(Long equipmentId) {
    this.equipmentId = equipmentId;
  }

  public Long getWorkerId() {
    return workerId;
  }

  public void setWorkerId(Long workerId) {
    this.workerId = workerId;
  }

  public LocalDateTime getStartTime() {
    return startTime;
  }

  public void setStartTime(LocalDateTime startTime) {
    this.startTime = startTime;
  }

  public LocalDateTime getEndTime() {
    return endTime;
  }

  public void setEndTime(LocalDateTime endTime) {
    this.endTime = endTime;
  }

  public String getSchedulingStatus() {
    return schedulingStatus;
  }

  public void setSchedulingStatus(String schedulingStatus) {
    this.schedulingStatus = schedulingStatus;
  }

  public String getConflictReason() {
    return conflictReason;
  }

  public void setConflictReason(String conflictReason) {
    this.conflictReason = conflictReason;
  }

  public String getAllocationReason() {
    return allocationReason;
  }

  public void setAllocationReason(String allocationReason) {
    this.allocationReason = allocationReason;
  }
}
