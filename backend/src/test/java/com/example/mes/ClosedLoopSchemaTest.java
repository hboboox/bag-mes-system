package com.example.mes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 校验 01~04 脚本：23 张表齐全、实验三种子数据完整，以及 03 闭环四表的外键/CHECK 在数据库层生效。
 * 每个用例在事务内执行并回滚，不污染其他测试。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ClosedLoopSchemaTest {

    private static final List<String> TABLES = List.of(
            // 01 实验三排产 15 张
            "work_order", "operation", "equipment", "shift", "scheduling_task", "scheduling_strategy_param",
            "task_work_order", "work_order_reservation", "equipment_operation_capability", "equipment_shift",
            "worker", "worker_skill", "worker_shift", "scheduling_result", "scheduling_result_detail",
            // 02 物料/BOM/库存台账 3 张 + 系统审计 1 张
            "mes_material", "mes_bom", "mes_material_stock", "mes_operation_log",
            // 03 闭环 4 张
            "work_dispatch", "production_report", "salary_rule", "salary_settlement");

    @Autowired
    private JdbcTemplate jdbc;

    private long orderId;
    private long operationId;
    private long equipmentId;
    private long workerId;
    private long otherWorkerId;
    private long detailId;

    @BeforeEach
    void prepareScheduledDetail() {
        orderId = id("SELECT id FROM work_order WHERE order_no = 'DEMO-BAG-001'");
        operationId = id("SELECT id FROM operation WHERE work_order_id = ? AND operation_code = 'SEW'", orderId);
        equipmentId = id("SELECT id FROM equipment WHERE equipment_code = 'DEMO-EQ-002'");
        workerId = id("SELECT id FROM worker WHERE worker_code = 'DEMO-WORKER-2'");
        otherWorkerId = id("SELECT id FROM worker WHERE worker_code = 'DEMO-WORKER-3'");

        jdbc.update("INSERT INTO scheduling_task (task_no, request_key, active_fingerprint, strategy_type, param_snapshot, "
                + "selection_snapshot, status, plan_start_time, plan_end_time) VALUES ('T-CL-1', 'REQ-CL-1', NULL, "
                + "'HYBRID_EDD_SPT', '{}', '[]', 'COMPLETED', '2026-12-01 08:00:00', '2026-12-05 17:00:00')");
        long taskId = id("SELECT id FROM scheduling_task WHERE task_no = 'T-CL-1'");
        jdbc.update("INSERT INTO scheduling_result (task_id, version_no, algorithm_version, input_snapshot, scheduling_status) "
                + "VALUES (?, 1, 'test', '{}', 'FEASIBLE')", taskId);
        long resultId = id("SELECT id FROM scheduling_result WHERE task_id = ?", taskId);
        jdbc.update("INSERT INTO scheduling_result_detail (result_id, work_order_id, operation_id, equipment_id, worker_id, "
                + "start_time, end_time, scheduling_status) VALUES (?, ?, ?, ?, ?, '2026-12-01 08:00:00', "
                + "'2026-12-01 11:00:00', 'SCHEDULED')", resultId, orderId, operationId, equipmentId, workerId);
        detailId = id("SELECT id FROM scheduling_result_detail WHERE result_id = ?", resultId);
    }

    @Test
    void all23TablesExist() {
        for (String t : TABLES) {
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = ?", Integer.class, t);
            assertTrue(n != null && n >= 1, "缺少表: " + t);
        }
        assertEquals(23, TABLES.size());
    }

    @Test
    void experiment3SeedIsComplete() {
        assertEquals(4, count("SELECT COUNT(*) FROM work_order WHERE order_no LIKE 'DEMO-BAG-%'"));
        assertEquals(24, count("SELECT COUNT(*) FROM operation"));
        assertEquals(7, count("SELECT COUNT(*) FROM equipment"));
        assertEquals(6, count("SELECT COUNT(*) FROM equipment_operation_capability"));
        // 12-01~12-05 白班 5 个 + 12-06~12-31 白班 26 个、夜班 26 个（ADR-016）
        assertEquals(57, count("SELECT COUNT(*) FROM shift"));
        assertEquals(6, count("SELECT COUNT(*) FROM worker"));
        assertEquals(6, count("SELECT COUNT(*) FROM worker_skill"));
        assertEquals(7 * 57, count("SELECT COUNT(*) FROM equipment_shift"));
        assertEquals(6 * 57, count("SELECT COUNT(*) FROM worker_shift"));
    }

    @Test
    void fullChainDispatchReportSettlementSucceeds() {
        long dispatchId = dispatch("WD-1", operationId, workerId);
        long reportId = report("PR-1", dispatchId, workerId, 100, 98, 2);
        long ruleId = rule("R-SEW", 1, true);
        jdbc.update("INSERT INTO salary_settlement (worker_id, production_report_id, salary_rule_id, settle_period, "
                + "piece_amount, time_amount, deduct_amount, total_amount, status) "
                + "VALUES (?, ?, ?, '2026-12', 147.00, 0, 1.00, 146.00, 'DRAFT')", workerId, reportId, ruleId);
        assertEquals(1, count("SELECT COUNT(*) FROM salary_settlement WHERE production_report_id = " + reportId));
    }

    @Test
    void dispatchOperationMustBelongToWorkOrder() {
        long foreignOperation = id("SELECT o.id FROM operation o JOIN work_order w ON w.id = o.work_order_id "
                + "WHERE w.order_no = 'DEMO-BAG-002' AND o.operation_code = 'SEW'");
        assertThrows(DataIntegrityViolationException.class, () -> dispatch("WD-BAD", foreignOperation, workerId));
    }

    @Test
    void reportWorkerMustMatchDispatch() {
        long dispatchId = dispatch("WD-2", operationId, workerId);
        assertThrows(DataIntegrityViolationException.class, () -> report("PR-BAD", dispatchId, otherWorkerId, 10, 10, 0));
    }

    @Test
    void reportQuantitiesMustBalance() {
        long dispatchId = dispatch("WD-3", operationId, workerId);
        assertThrows(DataIntegrityViolationException.class, () -> report("PR-BAD", dispatchId, workerId, 10, 9, 0));
    }

    @Test
    void settlementTotalMustEqualPiecePlusTimeMinusDeduct() {
        long reportId = report("PR-4", dispatch("WD-4", operationId, workerId), workerId, 10, 10, 0);
        long ruleId = rule("R-SEW", 1, true);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO salary_settlement (worker_id, production_report_id, salary_rule_id, settle_period, "
                        + "piece_amount, time_amount, deduct_amount, total_amount, status) "
                        + "VALUES (?, ?, ?, '2026-12', 15.00, 0, 0, 99.00, 'DRAFT')", workerId, reportId, ruleId));
    }

    @Test
    void settlementWorkerMustBeReporter() {
        long reportId = report("PR-5", dispatch("WD-5", operationId, workerId), workerId, 10, 10, 0);
        long ruleId = rule("R-SEW", 1, true);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO salary_settlement (worker_id, production_report_id, salary_rule_id, settle_period, "
                        + "piece_amount, time_amount, deduct_amount, total_amount, status) "
                        + "VALUES (?, ?, ?, '2026-12', 15.00, 0, 0, 15.00, 'DRAFT')", otherWorkerId, reportId, ruleId));
    }

    @Test
    void onlyOneEnabledVersionPerRuleCode() {
        rule("R-SEW", 1, true);
        rule("R-SEW-OLD", 1, false);
        rule("R-SEW-OLD", 2, false);
        assertThrows(DataIntegrityViolationException.class, () -> rule("R-SEW", 2, true));
    }

    private long dispatch(String no, long opId, long worker) {
        jdbc.update("INSERT INTO work_dispatch (dispatch_no, scheduling_result_detail_id, work_order_id, operation_id, "
                + "equipment_id, worker_id, dispatch_qty, plan_start_time, plan_end_time, status) VALUES "
                + "(?, ?, ?, ?, ?, ?, 120, '2026-12-01 08:00:00', '2026-12-01 11:00:00', 'DISPATCHED')",
                no, detailId, orderId, opId, equipmentId, worker);
        return id("SELECT id FROM work_dispatch WHERE dispatch_no = ?", no);
    }

    private long report(String no, long dispatchId, long worker, int total, int ok, int bad) {
        jdbc.update("INSERT INTO production_report (report_no, work_dispatch_id, work_order_id, operation_id, worker_id, "
                + "actual_start_time, actual_end_time, actual_work_hours, report_qty, qualified_qty, defect_qty, "
                + "abnormal_flag, audit_status, audited_by, audited_at) VALUES (?, ?, ?, ?, ?, '2026-12-01 08:05:00', "
                + "'2026-12-01 11:10:00', 3.08, ?, ?, ?, FALSE, 'APPROVED', 'tester', '2026-12-01 12:00:00')",
                no, dispatchId, orderId, operationId, worker, total, ok, bad);
        return id("SELECT id FROM production_report WHERE report_no = ?", no);
    }

    private long rule(String code, int version, boolean enabled) {
        jdbc.update("INSERT INTO salary_rule (rule_code, rule_name, pay_mode, operation_code, piece_price, hourly_rate, "
                + "defect_deduct_price, version_no, enabled, active_rule_code, effective_from) "
                + "VALUES (?, '缝纫计件', 'PIECE', 'SEW', 1.5000, NULL, 0.5000, ?, ?, ?, '2026-12-01 00:00:00')",
                code, version, enabled, enabled ? code : null);
        return id("SELECT id FROM salary_rule WHERE rule_code = ? AND version_no = ?", code, version);
    }

    private long id(String sql, Object... args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? -1 : v;
    }

    private long count(String sql) {
        return id(sql);
    }
}
