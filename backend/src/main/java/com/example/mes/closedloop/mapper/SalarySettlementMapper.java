
package com.example.mes.closedloop.mapper;

import com.example.mes.closedloop.enums.SettlementStatus;
import com.example.mes.closedloop.vo.SalarySettlementView;
import com.example.mes.closedloop.vo.SalarySettlementView.WorkerTotal;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SalarySettlementMapper {
  String FILTERS = """
      <where>
        <if test='workerId != null'> AND s.worker_id=#{workerId}</if>
        <if test='settlePeriod != null'> AND s.settle_period=#{settlePeriod}</if>
        <if test='status != null'> AND s.status=#{status}</if>
      </where>
      """;

  record Report(long id, long workerId, String operationCode, int qualifiedQty, int defectQty, BigDecimal actualWorkHours) {}

  record Amounts(BigDecimal piece, BigDecimal time, BigDecimal deduction, BigDecimal total) {}

  @Select("""
      <script>
      SELECT p.id, p.worker_id, o.operation_code, p.qualified_qty, p.defect_qty, p.actual_work_hours
      FROM production_report p JOIN operation o ON o.id=p.operation_id
      WHERE p.audit_status='APPROVED'
        AND p.actual_end_time &gt;= #{start} AND p.actual_end_time &lt;= #{end}
        <if test='workerId != null'> AND p.worker_id=#{workerId}</if>
        AND NOT EXISTS (SELECT 1 FROM salary_settlement s WHERE s.production_report_id=p.id)
      ORDER BY p.id
      </script>
      """)
  List<Report> candidates(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
      @Param("workerId") Long workerId);

  @Select("SELECT id FROM production_report WHERE id=#{id} AND audit_status='APPROVED' FOR UPDATE")
  Long lockApprovedReport(long id);

  @Select("SELECT COUNT(*) FROM salary_settlement WHERE production_report_id=#{reportId}")
  int countSettlements(long reportId);

  @Insert("""
      INSERT INTO salary_settlement(worker_id, production_report_id, salary_rule_id, settle_period,
          piece_amount, time_amount, deduct_amount, total_amount, status)
      VALUES (#{report.workerId}, #{report.id}, #{ruleId}, #{period}, #{amounts.piece}, #{amounts.time},
          #{amounts.deduction}, #{amounts.total}, 'DRAFT')
      """)
  void insert(@Param("report") Report report, @Param("ruleId") long ruleId,
      @Param("period") String period, @Param("amounts") Amounts amounts);

  @Select({"<script>", """
      SELECT s.id, s.worker_id, k.worker_code, k.worker_name, s.production_report_id, p.report_no,
          w.order_no, o.operation_code, o.operation_name, p.qualified_qty, p.defect_qty, p.actual_work_hours,
          s.salary_rule_id, r.rule_code, r.rule_name, r.pay_mode, r.version_no, s.settle_period,
          s.piece_amount, s.time_amount, s.deduct_amount, s.total_amount, s.status, s.created_at, s.updated_at
      FROM salary_settlement s
      JOIN production_report p ON p.id=s.production_report_id
      JOIN worker k ON k.id=s.worker_id
      JOIN work_order w ON w.id=p.work_order_id
      JOIN operation o ON o.id=p.operation_id
      JOIN salary_rule r ON r.id=s.salary_rule_id
      """, FILTERS, " ORDER BY s.id LIMIT #{limit} OFFSET #{offset}", "</script>"})
  List<SalarySettlementView> list(@Param("workerId") Long workerId, @Param("settlePeriod") String period,
      @Param("status") SettlementStatus status, @Param("limit") int limit, @Param("offset") int offset);

  @Select({"<script>", """
      SELECT worker_id, COUNT(*) AS report_count, SUM(piece_amount) AS piece_amount,
          SUM(time_amount) AS time_amount, SUM(deduct_amount) AS deduct_amount, SUM(total_amount) AS total_amount
      FROM salary_settlement s
      """, FILTERS, " GROUP BY s.worker_id ORDER BY s.worker_id", "</script>"})
  List<WorkerTotal> totals(@Param("workerId") Long workerId, @Param("settlePeriod") String period,
      @Param("status") SettlementStatus status);
}
