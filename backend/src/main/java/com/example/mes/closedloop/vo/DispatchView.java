package com.example.mes.closedloop.vo;

import java.time.LocalDateTime;
import lombok.Data;

/** 派工单展示对象：派工单本身 + 工单号、产品、工序、设备、操作工等关联信息。 */
@Data
public class DispatchView {
  private Long id;
  private String dispatchNo;
  private Long schedulingResultDetailId;
  private Long resultId;
  private Long taskId;
  private Long workOrderId;
  private String orderNo;
  private String productName;
  private String productCode;
  private Long operationId;
  private String operationCode;
  private String operationName;
  private Integer sequenceNo;
  private Long equipmentId;
  private String equipmentCode;
  private String equipmentName;
  private Long workerId;
  private String workerCode;
  private String workerName;
  private Integer dispatchQty;
  private LocalDateTime planStartTime;
  private LocalDateTime planEndTime;
  private String status;
  private String remark;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
