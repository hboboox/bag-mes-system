
package com.example.mes.closedloop.mapper;

import com.example.mes.closedloop.dto.ProductionReportRequest;
import com.example.mes.closedloop.enums.DispatchStatus;
import com.example.mes.closedloop.enums.ReportAuditStatus;
import com.example.mes.closedloop.vo.ProductionReportView;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface ProductionReportMapper {
  String VIEW = """
      SELECT p.id, p.report_no, p.work_dispatch_id, d.dispatch_no, p.work_order_id, w.order_no,
          w.product_name, p.operation_id, o.operation_code, o.operation_name, p.worker_id, k.worker_code, k.worker_name,
          p.actual_start_time, p.actual_end_time, p.actual_work_hours, p.report_qty, p.qualified_qty, p.defect_qty,
          p.abnormal_flag, p.abnormal_desc, p.audit_status, p.audited_by, p.audited_at, p.audit_comment,
          p.created_at, p.updated_at
      FROM production_report p
      JOIN work_dispatch d ON d.id=p.work_dispatch_id
      JOIN work_order w ON w.id=p.work_order_id
      JOIN operation o ON o.id=p.operation_id
      JOIN worker k ON k.id=p.worker_id
      """;

  record Dispatch(long id, long workOrderId, long operationId, long workerId, int dispatchQty, DispatchStatus status) {}

  @Select("""
      SELECT id, work_order_id, operation_id, worker_id, dispatch_qty, status
      FROM work_dispatch WHERE id=#{id} FOR UPDATE
      """)
  Dispatch lockDispatch(long id);

  @Select("""
      SELECT COUNT(*)
      FROM work_dispatch d
      JOIN operation o ON o.id=d.operation_id
      JOIN scheduling_result_detail detail ON detail.id=d.scheduling_result_detail_id
      WHERE d.id=#{id} AND o.predecessor_operation_id IS NOT NULL
        AND NOT EXISTS (
          SELECT 1 FROM scheduling_result_detail previous_detail
          JOIN work_dispatch previous ON previous.scheduling_result_detail_id=previous_detail.id
          WHERE previous_detail.result_id=detail.result_id
            AND previous_detail.operation_id=o.predecessor_operation_id
            AND previous.status='COMPLETED')
      """)
  int countIncompletePredecessors(long id);

  @Select("""
      SELECT COALESCE(SUM(report_qty), 0) FROM production_report
      WHERE work_dispatch_id=#{dispatchId} AND audit_status IN ('PENDING','APPROVED')
      """)
  long submittedQuantity(long dispatchId);

  @Select("""
      SELECT COALESCE(SUM(qualified_qty), 0) FROM production_report
      WHERE work_dispatch_id=#{dispatchId} AND audit_status='APPROVED'
      """)
  long approvedQualifiedQuantity(long dispatchId);

  @Insert("""
      INSERT INTO production_report(report_no, work_dispatch_id, work_order_id, operation_id, worker_id,
          actual_start_time, actual_end_time, actual_work_hours, report_qty, qualified_qty, defect_qty,
          abnormal_flag, abnormal_desc, audit_status)
      VALUES (#{reportNo}, #{dispatch.id}, #{dispatch.workOrderId}, #{dispatch.operationId}, #{dispatch.workerId},
          #{request.actualStartTime}, #{request.actualEndTime}, #{request.actualWorkHours},
          #{request.reportQty}, #{request.qualifiedQty}, #{request.defectQty},
          #{request.abnormalFlag}, #{request.abnormalDesc}, 'PENDING')
      """)
  void insert(@Param("reportNo") String reportNo, @Param("dispatch") Dispatch dispatch,
      @Param("request") ProductionReportRequest request);

  @Select(VIEW + " WHERE p.report_no=#{reportNo}")
  ProductionReportView findByNumber(String reportNo);

  @Select(VIEW + " WHERE p.id=#{id}")
  ProductionReportView findById(long id);

  @Select("SELECT work_dispatch_id FROM production_report WHERE id=#{id}")
  Long findDispatchId(long id);

  @Update("""
      UPDATE production_report SET audit_status=#{audit.auditStatus}, audited_by=#{audit.auditedBy},
          audited_at=#{auditedAt}, audit_comment=#{audit.auditComment}
      WHERE id=#{id} AND audit_status='PENDING'
      """)
  int audit(@Param("id") long id, @Param("audit") ProductionReportRequest.Audit audit,
      @Param("auditedAt") LocalDateTime auditedAt);

  @Select({"<script>", VIEW, "<where>",
      "<if test='workOrderId != null'> AND p.work_order_id=#{workOrderId}</if>",
      "<if test='workDispatchId != null'> AND p.work_dispatch_id=#{workDispatchId}</if>",
      "<if test='workerId != null'> AND p.worker_id=#{workerId}</if>",
      "<if test='auditStatus != null'> AND p.audit_status=#{auditStatus}</if>",
      "<if test='abnormalFlag != null'> AND p.abnormal_flag=#{abnormalFlag}</if>",
      "</where>", " ORDER BY p.id DESC LIMIT #{limit} OFFSET #{offset}", "</script>"})
  List<ProductionReportView> list(@Param("workOrderId") Long workOrderId, @Param("workDispatchId") Long workDispatchId,
      @Param("workerId") Long workerId,
      @Param("auditStatus") ReportAuditStatus auditStatus, @Param("abnormalFlag") Boolean abnormalFlag,
      @Param("limit") int limit, @Param("offset") int offset);
}
