
package com.example.mes.closedloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BusinessFlowApiTest {
  @Autowired WebApplicationContext context;
  @Autowired JdbcTemplate jdbc;
  @Autowired PlatformTransactionManager transactionManager;

  private MockMvc mvc;
  private long orderId;
  private long taskId;
  private long dispatchId;
  private long workerId;

  @BeforeEach
  void setUp() throws Exception {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
    orderId = id("SELECT id FROM work_order WHERE order_no='DEMO-BAG-001'");
    workerId = id("SELECT id FROM worker WHERE worker_code='DEMO-WORKER-1'");
  }

  @Test
  void bomAggregatesTheSameLeafFromTwoBranchesWithIndependentLossFactors() throws Exception {
    mvc.perform(get("/api/work-orders/{id}/bom-requirements", orderId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("OK"))
        .andExpect(jsonPath("$.data.requirements[?(@.materialCode == 'M01-001')].netQty", org.hamcrest.Matchers.contains(78.0)))
        .andExpect(jsonPath("$.data.requirements[?(@.materialCode == 'M01-001')].requiredQty",
            org.hamcrest.Matchers.contains(85.925)));
  }

  @Test
  void emptyStockClearsReadyAndExactStockSetsItAgain() throws Exception {
    json(post("/api/work-orders/{id}/kitting-check", orderId), """
        {"availableStocks":[]}
        """).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.kittingPassed").value(false))
        .andExpect(jsonPath("$.data.items[?(@.materialCode == 'M01-001')].shortageQty",
            org.hamcrest.Matchers.contains(85.925)));
    assertThat(id("SELECT COUNT(*) FROM work_order WHERE id=? AND material_ready=FALSE", orderId)).isEqualTo(1);

    // A single raw-material line makes the exact equality boundary easy to verify.
    jdbc.update("DELETE FROM mes_bom WHERE parent_code='F-001' AND component_code<>'M05-002'");
    json(post("/api/work-orders/{id}/kitting-check", orderId), """
        {"availableStocks":[{"materialCode":"M05-002","availableQty":31.560}]}
        """).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.kittingPassed").value(true))
        .andExpect(jsonPath("$.data.items[0].shortageQty").value(0));
    assertThat(id("SELECT COUNT(*) FROM work_order WHERE id=? AND material_ready=TRUE", orderId)).isEqualTo(1);
  }

  @Test
  void kittingRejectsDuplicateStockEntriesAndPreservesReady() throws Exception {
    var ready = jdbc.queryForObject("SELECT material_ready FROM work_order WHERE id=?", Boolean.class, orderId);
    json(post("/api/work-orders/{id}/kitting-check", orderId), """
        {"availableStocks":[{"materialCode":"M05-002","availableQty":8},
         {"materialCode":"M05-002","availableQty":25}]}
        """).andExpect(status().isBadRequest());
    assertThat(jdbc.queryForObject("SELECT material_ready FROM work_order WHERE id=?", Boolean.class, orderId))
        .isEqualTo(ready);
  }

  @Test
  void legacyOrderWithoutProductCodeReturnsAConflict() throws Exception {
    jdbc.update("UPDATE work_order SET product_code=NULL WHERE id=?", orderId);
    mvc.perform(get("/api/work-orders/{id}/bom-requirements", orderId))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
  }

  @ParameterizedTest
  @CsvSource({"9,0,1.25,09:30:00,false", "10,0,0,09:30:00,false",
      "10,0,1.25,08:00:00,false", "10,0,1.25,09:30:00,true",
      "10,0,1.25,08:00:00.0009,false", "10,0,1.251,09:30:00,false"})
  void rejectsInvalidReport(int good, int defect, String hours, String end, boolean abnormal) throws Exception {
    dispatch("DISPATCHED", "CUT");
    submit(dispatchId, 10, good, defect, hours, end, abnormal, null)
        .andExpect(status().isBadRequest());
    assertThat(id("SELECT COUNT(*) FROM production_report WHERE work_dispatch_id=?", dispatchId)).isZero();
  }

  @ParameterizedTest
  @CsvSource({"PENDING", "COMPLETED", "CANCELLED"})
  void rejectsReportsOnInactiveDispatches(String state) throws Exception {
    dispatch(state, "CUT");
    submit(dispatchId, 1, 1, 0).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DISPATCH_NOT_REPORTABLE"));
  }

  @Test
  void preventsOverReportingAcrossPendingAndApprovedButFreesRejectedQuantity() throws Exception {
    dispatch("DISPATCHED", "CUT");
    submit(dispatchId, 55, 55, 0).andExpect(status().isCreated());
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    submit(dispatchId, 50, 50, 0).andExpect(status().isCreated());
    submit(dispatchId, 16, 16, 0).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("REPORT_QTY_EXCEEDED"));
    audit(lastReportId(dispatchId), "REJECTED").andExpect(status().isOk());
    submit(dispatchId, 65, 65, 0).andExpect(status().isCreated());
  }

  @Test
  void manualCompletionRequiresApprovedReportsCoveringDispatchQuantity() throws Exception {
    dispatch("IN_PROGRESS", "CUT");
    complete().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REPORT_NOT_ENOUGH"));

    submit(dispatchId, 100, 100, 0).andExpect(status().isCreated());
    complete().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REPORT_PENDING_AUDIT"));
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    complete().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REPORT_NOT_ENOUGH"));
    assertThat(dispatchState()).isEqualTo("IN_PROGRESS");

    // 报满 120 件但含 20 件次品：审核不会自动完工，由班组长手动完工收口
    submit(dispatchId, 20, 0, 20).andExpect(status().isCreated());
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    assertThat(dispatchState()).isEqualTo("IN_PROGRESS");
    complete().andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
  }

  private ResultActions complete() throws Exception {
    return json(patch("/api/dispatches/{id}/status", dispatchId), """
        {"status":"COMPLETED","remark":"人工完工"}
        """);
  }

  @Test
  void approvalCompletesDispatchOnlyAtTheCumulativeQualifiedTarget() throws Exception {
    dispatch("DISPATCHED", "CUT");
    submit(dispatchId, 40, 40, 0).andExpect(status().isCreated());
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    assertThat(dispatchState()).isEqualTo("IN_PROGRESS");
    submit(dispatchId, 80, 80, 0).andExpect(status().isCreated());
    assertThat(dispatchState()).isEqualTo("IN_PROGRESS");

    long report = lastReportId(dispatchId);
    audit(report, "APPROVED").andExpect(status().isOk())
        .andExpect(jsonPath("$.data.auditedBy").value("shift-lead"))
        .andExpect(jsonPath("$.data.auditComment").value("checked"))
        .andExpect(jsonPath("$.data.auditedAt").exists());
    assertThat(dispatchState()).isEqualTo("COMPLETED");
    audit(report, "REJECTED").andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("REPORT_ALREADY_AUDITED"));
    assertThat(jdbc.queryForObject("SELECT audit_status FROM production_report WHERE id=?", String.class, report))
        .isEqualTo("APPROVED");
  }

  @Test
  void predecessorCompletionUnlocksReportingOnTheNextOperation() throws Exception {
    dispatch("DISPATCHED", "CUT");
    long sewingDispatch = addDispatch("DISPATCHED", "SEW", "DEMO-EQ-002", "DEMO-WORKER-2");
    submit(sewingDispatch, 1, 1, 0).andExpect(status().isConflict());
    submit(dispatchId, 120, 120, 0).andExpect(status().isCreated());
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    submit(sewingDispatch, 1, 1, 0).andExpect(status().isCreated());
  }

  @Test
  void approvedDefectsDoNotCountTowardCompletionAndReportFiltersAreCombined() throws Exception {
    dispatch("IN_PROGRESS", "CUT");
    submit(dispatchId, 120, 119, 1, "1.25", "09:30:00", true, "machine stop")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.reportNo").isNotEmpty())
        .andExpect(jsonPath("$.data.workerId").value(workerId));
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    assertThat(dispatchState()).isEqualTo("IN_PROGRESS");
    mvc.perform(get("/api/production-reports").param("workOrderId", Long.toString(orderId))
            .param("workerId", Long.toString(workerId)).param("auditStatus", "APPROVED")
            .param("abnormalFlag", "true"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
    mvc.perform(get("/api/production-reports").param("abnormalFlag", "false"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
  }

  @Test
  void onlyApprovedReportsAreSettledOnceUsingTheSpecificRuleAndRoundedDeductions() throws Exception {
    dispatch("DISPATCHED", "CUT");
    createAndEnable("GENERAL", null, "MIXED", "0.25", "12.00", "0");
    long specific = createAndEnable("CUT-PAY", "CUT", "MIXED", "1.2345", "10.03", "0.3333");

    submit(dispatchId, 12, 9, 3).andExpect(status().isCreated());
    long approved = lastReportId(dispatchId);
    audit(approved, "APPROVED").andExpect(status().isOk());
    submit(dispatchId, 5, 5, 0).andExpect(status().isCreated());
    long pending = lastReportId(dispatchId);
    submit(dispatchId, 3, 3, 0).andExpect(status().isCreated());
    long rejected = lastReportId(dispatchId);
    audit(rejected, "REJECTED").andExpect(status().isOk());

    calculate("2026-11", null).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.settledCount").value(0));
    calculate("2026-12", workerId).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.settledCount").value(1));
    calculate("2026-12", null).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.settledCount").value(0));

    assertThat(jdbc.queryForList("SELECT production_report_id FROM salary_settlement WHERE production_report_id IN (?,?,?)",
        Long.class, approved, pending, rejected)).containsExactly(approved);
    mvc.perform(get("/api/salary-settlements").param("includeTotals", "true").param("workerId", Long.toString(workerId))
            .param("settlePeriod", "2026-12").param("status", "DRAFT"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.details.length()").value(1))
        .andExpect(jsonPath("$.data.details[0].salaryRuleId").value(specific))
        .andExpect(jsonPath("$.data.details[0].pieceAmount").value(11.11))
        .andExpect(jsonPath("$.data.details[0].timeAmount").value(12.54))
        .andExpect(jsonPath("$.data.details[0].deductAmount").value(1.00))
        .andExpect(jsonPath("$.data.workerTotals[0].totalAmount").value(22.65));
    mvc.perform(get("/api/salary-settlements").param("includeTotals", "true").param("status", "PAID"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.details.length()").value(0))
        .andExpect(jsonPath("$.data.workerTotals.length()").value(0));
  }

  @Test
  void generalRuleCapsDeductionAndVersionSwitchKeepsHistoricalRuleReference() throws Exception {
    dispatch("DISPATCHED", "CUT");
    long old = createAndEnable("GENERAL", null, "PIECE", "1", null, "100");
    submit(dispatchId, 3, 2, 1).andExpect(status().isCreated());
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    calculate("2026-12", null).andExpect(status().isOk());

    long newer = createAndEnable("general", null, "TIME", null, "8", "0");
    assertThat(id("SELECT COUNT(*) FROM salary_rule WHERE id=? AND enabled=FALSE AND active_rule_code IS NULL", old))
        .isEqualTo(1);
    assertThat(id("SELECT COUNT(*) FROM salary_rule WHERE id=? AND version_no=2 AND active_rule_code=rule_code", newer))
        .isEqualTo(1);
    submit(dispatchId, 1, 1, 0).andExpect(status().isCreated());
    audit(lastReportId(dispatchId), "APPROVED").andExpect(status().isOk());
    calculate("2026-12", null).andExpect(status().isOk()).andExpect(jsonPath("$.data.settledCount").value(1));

    mvc.perform(get("/api/salary-rules"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2));
    mvc.perform(get("/api/salary-settlements").param("includeTotals", "true"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.details[0].salaryRuleId").value(old))
        .andExpect(jsonPath("$.data.details[0].deductAmount").value(2))
        .andExpect(jsonPath("$.data.details[0].totalAmount").value(0))
        .andExpect(jsonPath("$.data.details[1].salaryRuleId").value(newer))
        .andExpect(jsonPath("$.data.details[1].timeAmount").value(10))
        .andExpect(jsonPath("$.data.workerTotals[0].totalAmount").value(10));
  }

  @Test
  void missingRuleIsReportedAndInvalidMonthIsRejected() throws Exception {
    dispatch("DISPATCHED", "CUT");
    submit(dispatchId, 1, 1, 0).andExpect(status().isCreated());
    long report = lastReportId(dispatchId);
    audit(report, "APPROVED").andExpect(status().isOk());
    calculate("2026-13", null).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    calculate("2026-12", null).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.settledCount").value(0))
        .andExpect(jsonPath("$.data.skippedCount").value(1))
        .andExpect(jsonPath("$.data.skipped[0].productionReportId").value(report));
    assertThat(id("SELECT COUNT(*) FROM salary_settlement WHERE production_report_id=?", report)).isZero();
  }

  @Test
  void frontendContractSupportsPostAuditRuleToggleAndSettlementArray() throws Exception {
    dispatch("DISPATCHED", "CUT");
    long rule = createAndEnable("CUT", "CUT", "PIECE", "2", null, null);
    mvc.perform(post("/api/salary-rules/{id}/disable", rule))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(false));
    mvc.perform(get("/api/salary-rules").param("operationCode", "CUT").param("enabled", "true"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    mvc.perform(post("/api/salary-rules/{id}/enable", rule))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(true));

    submit(dispatchId, 2, 2, 0).andExpect(status().isCreated());
    long report = lastReportId(dispatchId);
    json(post("/api/production-reports/{id}/audit", report), """
        {"auditStatus":"REJECTED","auditedBy":"shift-lead","auditComment":" "}
        """).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    json(post("/api/production-reports/{id}/audit", report), """
        {"auditStatus":"APPROVED","auditedBy":"shift-lead"}
        """).andExpect(status().isOk());
    mvc.perform(get("/api/production-reports/{id}", report))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.operationCode").value("CUT"))
        .andExpect(jsonPath("$.data.dispatchNo").value("DIS-FLOW-CUT"));
    mvc.perform(get("/api/production-reports").param("workDispatchId", Long.toString(dispatchId)))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
    calculate("2026-12", null).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalAmount").value(4.0));
    mvc.perform(get("/api/salary-settlements").param("settlePeriod", "2026-12"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].reportNo").isNotEmpty())
        .andExpect(jsonPath("$.data[0].ruleCode").value("CUT"))
        .andExpect(jsonPath("$.data[0].workerCode").value("DEMO-WORKER-1"));
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void concurrentRequestsRespectReportQuotaAndSingleSettlement() throws Exception {
    TransactionTemplate transaction = new TransactionTemplate(transactionManager);
    transaction.executeWithoutResult(ignored -> dispatch("DISPATCHED", "CUT"));
    try {
      createAndEnable("CONCURRENT-FLOW-TEST", null, "PIECE", "2", null, "0");
      assertThat(runConcurrently(() -> submit(dispatchId, 75, 75, 0).andReturn().getResponse().getStatus()))
          .containsExactlyInAnyOrder(201, 409);
      long report = lastReportId(dispatchId);
      audit(report, "APPROVED").andExpect(status().isOk());
      assertThat(runConcurrently(() -> calculate("2026-12", workerId).andReturn().getResponse().getStatus()))
          .containsExactly(200, 200);
      assertThat(id("SELECT COUNT(*) FROM salary_settlement WHERE production_report_id=?", report)).isEqualTo(1);
    } finally {
      transaction.executeWithoutResult(ignored -> {
        jdbc.update("""
            DELETE FROM salary_settlement WHERE production_report_id IN
                (SELECT id FROM production_report WHERE work_dispatch_id=?)
            """, dispatchId);
        jdbc.update("DELETE FROM production_report WHERE work_dispatch_id=?", dispatchId);
        jdbc.update("DELETE FROM salary_rule WHERE rule_code='CONCURRENT-FLOW-TEST'");
        jdbc.update("DELETE FROM work_dispatch WHERE id=?", dispatchId);
        jdbc.update("""
            DELETE FROM scheduling_result_detail WHERE result_id IN
                (SELECT id FROM scheduling_result WHERE task_id=?)
            """, taskId);
        jdbc.update("DELETE FROM scheduling_result WHERE task_id=?", taskId);
        jdbc.update("DELETE FROM scheduling_task WHERE id=?", taskId);
      });
    }
  }

  private static List<Integer> runConcurrently(Callable<Integer> request) throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    Callable<Integer> concurrentRequest = () -> {
      start.await();
      return request.call();
    };
    try (var executor = Executors.newFixedThreadPool(2)) {
      var first = executor.submit(concurrentRequest);
      var second = executor.submit(concurrentRequest);
      start.countDown();
      return List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
    }
  }

  private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
    return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private ResultActions submit(long dispatch, int quantity, int good, int defect) throws Exception {
    return submit(dispatch, quantity, good, defect, "1.25", "09:30:00", false, null);
  }

  private ResultActions submit(long dispatch, int quantity, int good, int defect, String hours,
      String end, boolean abnormal, String description) throws Exception {
    return json(post("/api/production-reports"), """
        {"workDispatchId":%s,"actualStartTime":"2026-12-05T08:00:00","actualEndTime":"2026-12-05T%s",
         "actualWorkHours":%s,"reportQty":%s,"qualifiedQty":%s,"defectQty":%s,
         "abnormalFlag":%s,"abnormalDesc":%s}
        """.formatted(dispatch, end, hours, quantity, good, defect, abnormal,
        description == null ? "null" : "\"" + description + "\""));
  }

  private ResultActions audit(long reportId, String decision) throws Exception {
    return json(patch("/api/production-reports/{id}/audit", reportId), """
        {"auditStatus":"%s","auditedBy":"shift-lead","auditComment":"checked"}
        """.formatted(decision));
  }

  private ResultActions calculate(String period, Long worker) throws Exception {
    return json(post("/api/salary-settlements/calculate"),
        "{\"settlePeriod\":\"" + period + "\",\"workerId\":" + worker + "}");
  }

  private long createAndEnable(String code, String operation, String mode, String piece, String hourly, String deduct)
      throws Exception {
    json(post("/api/salary-rules"), """
        {"ruleCode":"%s","ruleName":"Workshop wage","operationCode":%s,"payMode":"%s",
         "piecePrice":%s,"hourlyRate":%s,"defectDeductPrice":%s,"effectiveFrom":"2026-11-01T00:00:00"}
        """.formatted(code, operation == null ? "null" : "\"" + operation + "\"", mode, piece, hourly, deduct))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.data.enabled").value(false));
    long rule = id("SELECT MAX(id) FROM salary_rule WHERE rule_code=?", code.toUpperCase(java.util.Locale.ROOT));
    mvc.perform(patch("/api/salary-rules/{id}/enable", rule))
        .andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(true));
    return rule;
  }

  private long dispatch(String state, String operation) {
    jdbc.update("""
        INSERT INTO scheduling_task(task_no,request_key,strategy_type,param_snapshot,selection_snapshot,status,
           plan_start_time,plan_end_time)
        VALUES ('T-FLOW','REQ-FLOW','HYBRID_EDD_SPT','{}','[]','COMPLETED',
                '2026-12-05 08:00:00','2026-12-05 17:00:00')
        """);
    taskId = id("SELECT id FROM scheduling_task WHERE task_no='T-FLOW'");
    jdbc.update("""
        INSERT INTO scheduling_result(task_id,version_no,algorithm_version,input_snapshot,scheduling_status)
        VALUES (?,1,'test','{}','PUBLISHED')
        """, taskId);
    dispatchId = addDispatch(state, operation, "DEMO-EQ-001", "DEMO-WORKER-1");
    return dispatchId;
  }

  private long addDispatch(String state, String operation, String equipmentCode, String workerCode) {
    long result = id("SELECT id FROM scheduling_result WHERE task_id=?", taskId);
    long op = id("SELECT id FROM operation WHERE work_order_id=? AND operation_code=?", orderId, operation);
    long equipment = id("SELECT id FROM equipment WHERE equipment_code=?", equipmentCode);
    long worker = id("SELECT id FROM worker WHERE worker_code=?", workerCode);
    jdbc.update("""
        INSERT INTO scheduling_result_detail(result_id,work_order_id,operation_id,equipment_id,worker_id,
                                             start_time,end_time,scheduling_status)
        VALUES (?,?,?,?,?,'2026-12-05 08:00:00','2026-12-05 09:30:00','SCHEDULED')
        """, result, orderId, op, equipment, worker);
    long detail = id("SELECT id FROM scheduling_result_detail WHERE result_id=? AND operation_id=?", result, op);
    String dispatchNo = "DIS-FLOW-" + operation;
    jdbc.update("""
        INSERT INTO work_dispatch(dispatch_no,scheduling_result_detail_id,work_order_id,operation_id,equipment_id,
                                  worker_id,dispatch_qty,plan_start_time,plan_end_time,status)
        VALUES (?,?,?,?,?,?,120,'2026-12-05 08:00:00','2026-12-05 09:30:00',?)
        """, dispatchNo, detail, orderId, op, equipment, worker, state);
    return id("SELECT id FROM work_dispatch WHERE dispatch_no=?", dispatchNo);
  }

  private String dispatchState() {
    return jdbc.queryForObject("SELECT status FROM work_dispatch WHERE id=?", String.class, dispatchId);
  }

  private long lastReportId(long dispatch) {
    return id("SELECT MAX(id) FROM production_report WHERE work_dispatch_id=?", dispatch);
  }

  private long id(String sql, Object... args) {
    return jdbc.queryForObject(sql, Long.class, args);
  }
}
