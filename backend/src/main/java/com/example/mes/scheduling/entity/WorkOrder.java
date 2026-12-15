package com.example.mes.scheduling.entity;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;

public class WorkOrder {
  private Long id;
  private String orderNo;
  private String productName;
  /** 产品编码，关联 mes_bom.parent_code；实验二/三存量工单为空（ADR-012）。 */
  private String productCode;
  private Integer quantity;
  private Integer priority;
  private LocalDateTime dueDate;
  private Boolean materialReady;
  private String status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  /** 只读：占用该工单的排产任务（work_order_reservation），未被占用为 null；仅 findById/findAll 填充。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String reservedTaskNo;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String reservedTaskStatus;

  /** 派生：是否可选入排产任务；仅工单查询接口经 {@link #evaluateSchedulability()} 填充，其他场景（如排产输入快照）不输出。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private Boolean schedulable;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  private String unschedulableReason;

  /**
   * 按创建排产任务的准入校验同口径计算不可排产原因（可排产时为 null）：
   * CANCELLED 已取消 / NOT_RELEASED 未下达 / SCHEDULED 已排产（占用任务已执行）/
   * IN_TASK 已被待执行任务占用 / MATERIAL_SHORT 物料未齐套。
   */
  public WorkOrder evaluateSchedulability() {
    String reason;
    if ("CANCELLED".equals(status)) reason = "CANCELLED";
    else if (!"RELEASED".equals(status)) reason = "NOT_RELEASED";
    else if (reservedTaskNo != null) reason = "PENDING".equals(reservedTaskStatus) ? "IN_TASK" : "SCHEDULED";
    else if (!Boolean.TRUE.equals(materialReady)) reason = "MATERIAL_SHORT";
    else reason = null;
    this.unschedulableReason = reason;
    this.schedulable = reason == null;
    return this;
  }

  public String getReservedTaskNo() {
    return reservedTaskNo;
  }

  public void setReservedTaskNo(String reservedTaskNo) {
    this.reservedTaskNo = reservedTaskNo;
  }

  public String getReservedTaskStatus() {
    return reservedTaskStatus;
  }

  public void setReservedTaskStatus(String reservedTaskStatus) {
    this.reservedTaskStatus = reservedTaskStatus;
  }

  public Boolean getSchedulable() {
    return schedulable;
  }

  public String getUnschedulableReason() {
    return unschedulableReason;
  }

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getOrderNo() {
    return orderNo;
  }

  public void setOrderNo(String orderNo) {
    this.orderNo = orderNo;
  }

  public String getProductName() {
    return productName;
  }

  public void setProductName(String productName) {
    this.productName = productName;
  }

  public String getProductCode() {
    return productCode;
  }

  public void setProductCode(String productCode) {
    this.productCode = productCode;
  }

  public Integer getQuantity() {
    return quantity;
  }

  public void setQuantity(Integer quantity) {
    this.quantity = quantity;
  }

  public Integer getPriority() {
    return priority;
  }

  public void setPriority(Integer priority) {
    this.priority = priority;
  }

  public LocalDateTime getDueDate() {
    return dueDate;
  }

  public void setDueDate(LocalDateTime dueDate) {
    this.dueDate = dueDate;
  }

  public Boolean getMaterialReady() {
    return materialReady;
  }

  public void setMaterialReady(Boolean materialReady) {
    this.materialReady = materialReady;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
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
