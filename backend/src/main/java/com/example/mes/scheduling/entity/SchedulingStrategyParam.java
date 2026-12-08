package com.example.mes.scheduling.entity;


public class SchedulingStrategyParam {
  private Long taskId;
  private Boolean priorityFirst;
  private Integer dueDateToleranceMinutes;
  private Integer setupPenaltyMinutes;
  private Boolean balanceLoad;
  private Boolean minimizeIdle;

  public Long getTaskId() {
    return taskId;
  }

  public void setTaskId(Long taskId) {
    this.taskId = taskId;
  }

  public Boolean getPriorityFirst() {
    return priorityFirst;
  }

  public void setPriorityFirst(Boolean priorityFirst) {
    this.priorityFirst = priorityFirst;
  }

  public Integer getDueDateToleranceMinutes() {
    return dueDateToleranceMinutes;
  }

  public void setDueDateToleranceMinutes(Integer dueDateToleranceMinutes) {
    this.dueDateToleranceMinutes = dueDateToleranceMinutes;
  }

  public Integer getSetupPenaltyMinutes() {
    return setupPenaltyMinutes;
  }

  public void setSetupPenaltyMinutes(Integer setupPenaltyMinutes) {
    this.setupPenaltyMinutes = setupPenaltyMinutes;
  }

  public Boolean getBalanceLoad() {
    return balanceLoad;
  }

  public void setBalanceLoad(Boolean balanceLoad) {
    this.balanceLoad = balanceLoad;
  }

  public Boolean getMinimizeIdle() {
    return minimizeIdle;
  }

  public void setMinimizeIdle(Boolean minimizeIdle) {
    this.minimizeIdle = minimizeIdle;
  }
}
