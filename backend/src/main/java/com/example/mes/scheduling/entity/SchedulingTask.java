package com.example.mes.scheduling.entity;

import java.time.LocalDateTime;

public class SchedulingTask {
  private Long id;
  private String taskNo;
  private String requestKey;
  private String activeFingerprint;
  private String strategyType;
  private String paramSnapshot;
  private String selectionSnapshot;
  private String status;
  private LocalDateTime planStartTime;
  private LocalDateTime planEndTime;
  private String remark;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getTaskNo() {
    return taskNo;
  }

  public void setTaskNo(String taskNo) {
    this.taskNo = taskNo;
  }

  public String getRequestKey() {
    return requestKey;
  }

  public void setRequestKey(String requestKey) {
    this.requestKey = requestKey;
  }

  public String getActiveFingerprint() {
    return activeFingerprint;
  }

  public void setActiveFingerprint(String activeFingerprint) {
    this.activeFingerprint = activeFingerprint;
  }

  public String getStrategyType() {
    return strategyType;
  }

  public void setStrategyType(String strategyType) {
    this.strategyType = strategyType;
  }

  public String getParamSnapshot() {
    return paramSnapshot;
  }

  public void setParamSnapshot(String paramSnapshot) {
    this.paramSnapshot = paramSnapshot;
  }

  public String getSelectionSnapshot() {
    return selectionSnapshot;
  }

  public void setSelectionSnapshot(String selectionSnapshot) {
    this.selectionSnapshot = selectionSnapshot;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public LocalDateTime getPlanStartTime() {
    return planStartTime;
  }

  public void setPlanStartTime(LocalDateTime planStartTime) {
    this.planStartTime = planStartTime;
  }

  public LocalDateTime getPlanEndTime() {
    return planEndTime;
  }

  public void setPlanEndTime(LocalDateTime planEndTime) {
    this.planEndTime = planEndTime;
  }

  public String getRemark() {
    return remark;
  }

  public void setRemark(String remark) {
    this.remark = remark;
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
