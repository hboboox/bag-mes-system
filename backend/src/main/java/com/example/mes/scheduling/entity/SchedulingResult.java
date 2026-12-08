package com.example.mes.scheduling.entity;

import java.time.LocalDateTime;

public class SchedulingResult {
  private Long id;
  private Long taskId;
  private Integer versionNo;
  private String algorithmVersion;
  private String inputSnapshot;
  private String schedulingStatus;
  private LocalDateTime createdAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getTaskId() {
    return taskId;
  }

  public void setTaskId(Long taskId) {
    this.taskId = taskId;
  }

  public Integer getVersionNo() {
    return versionNo;
  }

  public void setVersionNo(Integer versionNo) {
    this.versionNo = versionNo;
  }

  public String getAlgorithmVersion() {
    return algorithmVersion;
  }

  public void setAlgorithmVersion(String algorithmVersion) {
    this.algorithmVersion = algorithmVersion;
  }

  public String getInputSnapshot() {
    return inputSnapshot;
  }

  public void setInputSnapshot(String inputSnapshot) {
    this.inputSnapshot = inputSnapshot;
  }

  public String getSchedulingStatus() {
    return schedulingStatus;
  }

  public void setSchedulingStatus(String schedulingStatus) {
    this.schedulingStatus = schedulingStatus;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
