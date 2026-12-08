package com.example.mes.scheduling.entity;


public class Worker {
  private Long id;
  private String workerCode;
  private String workerName;
  private String status;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getWorkerCode() {
    return workerCode;
  }

  public void setWorkerCode(String workerCode) {
    this.workerCode = workerCode;
  }

  public String getWorkerName() {
    return workerName;
  }

  public void setWorkerName(String workerName) {
    this.workerName = workerName;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }
}
