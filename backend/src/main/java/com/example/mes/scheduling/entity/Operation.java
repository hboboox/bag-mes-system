package com.example.mes.scheduling.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Operation {
  private Long id;
  private Long workOrderId;
  private String operationCode;
  private String operationName;
  private Integer sequenceNo;
  private BigDecimal standardProcessingTime;
  private Long predecessorOperationId;
  private String requiredSkillCode;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getWorkOrderId() {
    return workOrderId;
  }

  public void setWorkOrderId(Long workOrderId) {
    this.workOrderId = workOrderId;
  }

  public String getOperationCode() {
    return operationCode;
  }

  public void setOperationCode(String operationCode) {
    this.operationCode = operationCode;
  }

  public String getOperationName() {
    return operationName;
  }

  public void setOperationName(String operationName) {
    this.operationName = operationName;
  }

  public Integer getSequenceNo() {
    return sequenceNo;
  }

  public void setSequenceNo(Integer sequenceNo) {
    this.sequenceNo = sequenceNo;
  }

  public BigDecimal getStandardProcessingTime() {
    return standardProcessingTime;
  }

  public void setStandardProcessingTime(BigDecimal standardProcessingTime) {
    this.standardProcessingTime = standardProcessingTime;
  }

  public Long getPredecessorOperationId() {
    return predecessorOperationId;
  }

  public void setPredecessorOperationId(Long predecessorOperationId) {
    this.predecessorOperationId = predecessorOperationId;
  }

  public String getRequiredSkillCode() {
    return requiredSkillCode;
  }

  public void setRequiredSkillCode(String requiredSkillCode) {
    this.requiredSkillCode = requiredSkillCode;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }
}
