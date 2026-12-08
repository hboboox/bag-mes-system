package com.example.mes.closedloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * 计划—执行—核算 端到端全链路（只走 HTTP 接口，不直接插派工数据）：
 * 建工单(F-001) → BOM 物料需求 → 齐套校验 → 提交并执行 HYBRID_EDD_SPT 排产 → 发布生成派工单
 * → 操作工报工（合格+次品） → 班组长审核（自动完工） → 配置薪资规则 → 月度核算（次品扣款、防重算）。
 * 每一步同时覆盖相应的边界与异常分支。整条链路在测试事务内执行，结束后回滚，不污染其他用例。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FullClosedLoopE2ETest {
  private static final String PERIOD = "2026-12";

  @Autowired WebApplicationContext context;
  @Autowired JdbcTemplate jdbc;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @Test
  void planExecuteAndSettleTheWholeLoop() throws Exception {
    String orderNo = "E2E-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

    // ---------- 1. 创建并下达工单：产品编码 F-001，初始未齐套 ----------
    json(post("/api/work-orders"), """
        {"orderNo":"%s","productName":"E2E 双肩包","quantity":20,"priority":5,
         "dueDate":"2026-12-04T18:00:00","materialReady":false,"status":"RELEASED","productCode":"F 001"}
        """.formatted(orderNo)).andExpect(status().isBadRequest()); // 异常：产品编码含空格
    long orderId = id(json(post("/api/work-orders"), """
        {"orderNo":"%s","productName":"E2E 双肩包","quantity":20,"priority":5,
         "dueDate":"2026-12-04T18:00:00","materialReady":false,"status":"RELEASED","productCode":"f-001"}
        """.formatted(orderNo))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.productCode").value("F-001"))); // 统一转大写，与 BOM 父项编码对齐

    long cut = id(json(post("/api/operations"), """
        {"workOrderId":%d,"operationCode":"CUT","operationName":"裁剪","sequenceNo":1,
         "standardProcessingTime":3.000,"requiredSkillCode":"CUT"}
        """.formatted(orderId)).andExpect(status().isCreated()));
    json(post("/api/operations"), """
        {"workOrderId":%d,"operationCode":"SEW","operationName":"缝纫","sequenceNo":2,
         "standardProcessingTime":4.500,"predecessorOperationId":%d,"requiredSkillCode":"SEW"}
        """.formatted(orderId, cut)).andExpect(status().isCreated());

    // ---------- 2. BOM 物料需求：逐级展开到叶子料，含损耗量 ≥ 净用量 ----------
    String reqBody = mvc.perform(get("/api/work-orders/{id}/bom-requirements", orderId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("OK"))
        .andExpect(jsonPath("$.data.productCode").value("F-001"))
        .andExpect(jsonPath("$.data.quantity").value(20))
        .andReturn().getResponse().getContentAsString();
    List<Map<String, Object>> leaves = JsonPath.read(reqBody, "$.data.requirements");
    assertThat(leaves).isNotEmpty();
    for (var leaf : leaves) {
      assertThat(dec(leaf.get("requiredQty"))).isGreaterThanOrEqualTo(dec(leaf.get("netQty")));
    }
    Map<String, BigDecimal> purchased = leaves.stream()
        .filter(l -> "外购".equals(l.get("procurementType")))
        .collect(Collectors.toMap(l -> (String) l.get("materialCode"), l -> dec(l.get("requiredQty"))));
    assertThat(purchased).isNotEmpty();

    // ---------- 3. 未齐套时提交排产任务即被拒（实验三规则） ----------
    taskRequest(orderId).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));

    // ---------- 4. 齐套校验：差 0.001 不通过；库存恰好等于需求时通过并回写 material_ready ----------
    String shortMaterial = purchased.keySet().iterator().next();
    json(post("/api/work-orders/{id}/kitting-check", orderId), stocks(purchased, shortMaterial, new BigDecimal("0.001")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.kittingPassed").value(false))
        .andExpect(jsonPath("$.data.items[?(@.materialCode == '%s')].shortageQty".formatted(shortMaterial),
            contains(0.001)));
    assertThat(bool("SELECT material_ready FROM work_order WHERE id=?", orderId)).isFalse();
    json(post("/api/work-orders/{id}/kitting-check", orderId), """
        {"availableStocks":[{"materialCode":"%1$s","availableQty":1},{"materialCode":"%1$s","availableQty":2}]}
        """.formatted(shortMaterial)).andExpect(status().isBadRequest()); // 异常：重复物料
    json(post("/api/work-orders/{id}/kitting-check", orderId), stocks(purchased, null, BigDecimal.ZERO))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.kittingPassed").value(true))
        .andExpect(jsonPath("$.data.items.length()").value(purchased.size()));
    assertThat(bool("SELECT material_ready FROM work_order WHERE id=?", orderId)).isTrue();

    // ---------- 5. 提交并执行 HYBRID_EDD_SPT 排产 ----------
    long taskId = submitTask(orderId);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", taskId))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.result.strategy").value("HYBRID_EDD_SPT"))
        .andExpect(jsonPath("$.data.result.schedulingStatus").value("FEASIBLE"))
        .andExpect(jsonPath("$.data.result.details.length()").value(2));

    // ---------- 6. 发布排产结果生成派工单；重复发布 409 ----------
    String published = mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.schedulingStatus").value("PUBLISHED"))
        .andExpect(jsonPath("$.data.dispatchCount").value(2))
        .andReturn().getResponse().getContentAsString();
    mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ALREADY_PUBLISHED"));
    long cutDispatch = dispatchOf(published, "CUT");
    long sewDispatch = dispatchOf(published, "SEW");
    long cutWorker = workerOf(published, "CUT");
    long sewWorker = workerOf(published, "SEW");

    // ---------- 7. 报工：前道未完工不得报后道；数量守恒与额度校验 ----------
    report(sewDispatch, 20, 20, 0, "2026-12-01T13:00:00", "2026-12-01T17:00:00", "4.00", false, null)
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
    report(cutDispatch, 20, 19, 0, "2026-12-01T08:00:00", "2026-12-01T10:30:00", "2.50", false, null)
        .andExpect(status().isBadRequest()); // 合格+次品≠报工数
    report(cutDispatch, 21, 21, 0, "2026-12-01T08:00:00", "2026-12-01T10:30:00", "2.50", false, null)
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REPORT_QTY_EXCEEDED"));
    report(cutDispatch, 20, 20, 0, "2026-12-01T10:30:00", "2026-12-01T08:00:00", "2.50", false, null)
        .andExpect(status().isBadRequest()); // 完工早于开工
    long cutReport = id(report(cutDispatch, 20, 20, 0, "2026-12-01T08:00:00", "2026-12-01T10:30:00", "2.50", false, null)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.auditStatus").value("PENDING")));
    assertThat(dispatchStatus(cutDispatch)).isEqualTo("IN_PROGRESS"); // 首次报工自动开工

    // ---------- 8. 班组长审核：合格数达标自动完工；重复审核 409 ----------
    json(post("/api/production-reports/{id}/audit", cutReport), """
        {"auditStatus":"REJECTED","auditedBy":"班组长"}
        """).andExpect(status().isBadRequest()); // 驳回必须写意见
    audit(cutReport, "APPROVED").andExpect(status().isOk())
        .andExpect(jsonPath("$.data.auditedAt").exists());
    assertThat(dispatchStatus(cutDispatch)).isEqualTo("COMPLETED");
    audit(cutReport, "APPROVED").andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("REPORT_ALREADY_AUDITED"));

    // 缝纫：18 合格 + 2 次品，带异常说明
    report(sewDispatch, 20, 18, 2, "2026-12-01T13:00:00", "2026-12-01T17:00:00", "4.00", true, null)
        .andExpect(status().isBadRequest()); // 有异常必须写说明
    long sewReport = id(report(sewDispatch, 20, 18, 2, "2026-12-01T13:00:00", "2026-12-01T17:00:00", "4.00",
        true, "来料色差 2 件").andExpect(status().isCreated()));
    audit(sewReport, "APPROVED").andExpect(status().isOk());
    // 业务边界：次品占用报工额度，报满 20 但合格仅 18，派工单保持生产中，且不能再追加报工
    assertThat(dispatchStatus(sewDispatch)).isEqualTo("IN_PROGRESS");
    report(sewDispatch, 2, 2, 0, "2026-12-01T17:00:00", "2026-12-01T17:30:00", "0.50", false, null)
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REPORT_QTY_EXCEEDED"));
    // 由班组长在派工台人工完工收口
    json(patch("/api/dispatches/{id}/status", sewDispatch), """
        {"status":"COMPLETED","remark":"2 件次品转返修，人工完工"}
        """).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));

    // ---------- 9. 配置薪资规则（版本化） ----------
    json(post("/api/salary-rules"), """
        {"ruleCode":"E2E-SEW","ruleName":"缺单价","payMode":"PIECE","operationCode":"SEW",
         "defectDeductPrice":0.8,"effectiveFrom":"2026-12-01T00:00:00"}
        """).andExpect(status().isBadRequest()); // 计件缺单价
    json(post("/api/salary-rules"), """
        {"ruleCode":"E2E-X","ruleName":"未知工序","payMode":"TIME","operationCode":"NOPE",
         "hourlyRate":30,"effectiveFrom":"2026-12-01T00:00:00"}
        """).andExpect(status().isBadRequest()); // 工序代码不存在
    long sewRule = id(json(post("/api/salary-rules"), """
        {"ruleCode":"e2e-sew","ruleName":"缝纫计件","payMode":"PIECE","operationCode":"SEW",
         "piecePrice":1.5,"defectDeductPrice":0.8,"effectiveFrom":"2026-12-01T00:00:00"}
        """).andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.ruleCode").value("E2E-SEW"))
        .andExpect(jsonPath("$.data.versionNo").value(1))
        .andExpect(jsonPath("$.data.enabled").value(false)));
    long cutRule = id(json(post("/api/salary-rules"), """
        {"ruleCode":"E2E-CUT","ruleName":"裁剪计时","payMode":"TIME","operationCode":"CUT",
         "hourlyRate":30,"effectiveFrom":"2026-12-01T00:00:00"}
        """).andExpect(status().isCreated()));

    // 规则未启用：核算跳过并说明原因，且不落结算单（之后仍可补算）
    calculate(PERIOD).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.settledCount").value(0))
        .andExpect(jsonPath("$.data.skipped[*].reason", hasItem("无可用薪资规则")));

    mvc.perform(post("/api/salary-rules/{id}/enable", sewRule)).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.enabled").value(true));
    mvc.perform(post("/api/salary-rules/{id}/enable", cutRule)).andExpect(status().isOk());

    // ---------- 10. 月度薪资核算：次品扣款 + 防重算 ----------
    json(post("/api/salary-settlements/calculate"), """
        {"settlePeriod":"2026-13"}
        """).andExpect(status().isBadRequest());
    // 缝纫 18×1.5=27.00，扣款 2×0.8=1.60，实发 25.40；裁剪 2.5h×30=75.00；合计 100.40
    calculate(PERIOD).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.settledCount").value(2))
        .andExpect(jsonPath("$.data.skippedCount").value(0))
        .andExpect(jsonPath("$.data.totalAmount").value(100.40));
    mvc.perform(get("/api/salary-settlements").param("settlePeriod", PERIOD).param("workerId", Long.toString(sewWorker)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[?(@.productionReportId == %d)].pieceAmount".formatted(sewReport), contains(27.00)))
        .andExpect(jsonPath("$.data[?(@.productionReportId == %d)].deductAmount".formatted(sewReport), contains(1.60)))
        .andExpect(jsonPath("$.data[?(@.productionReportId == %d)].totalAmount".formatted(sewReport), contains(25.40)))
        .andExpect(jsonPath("$.data[?(@.productionReportId == %d)].status".formatted(sewReport), contains("DRAFT")));
    mvc.perform(get("/api/salary-settlements").param("settlePeriod", PERIOD)
            .param("workerId", Long.toString(cutWorker)).param("includeTotals", "true"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.details[?(@.productionReportId == %d)].timeAmount".formatted(cutReport), contains(75.00)))
        .andExpect(jsonPath("$.data.workerTotals[?(@.workerId == %d)].totalAmount".formatted(cutWorker),
            hasItem(cutWorker == sewWorker ? 100.40 : 75.00)));

    // 防重算：再次核算不新增，结算单仍各 1 张
    calculate(PERIOD).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.settledCount").value(0))
        .andExpect(jsonPath("$.data.totalAmount").value(0.0));
    assertThat(count("SELECT COUNT(*) FROM salary_settlement WHERE production_report_id IN (?, ?)", cutReport, sewReport))
        .isEqualTo(2);

    // 启用新版本单价后，历史结算仍引用原版本，且仍不重算
    long sewRuleV2 = id(json(post("/api/salary-rules"), """
        {"ruleCode":"E2E-SEW","ruleName":"缝纫计件 v2","payMode":"PIECE","operationCode":"SEW",
         "piecePrice":2.0,"defectDeductPrice":0.8,"effectiveFrom":"2026-12-15T00:00:00"}
        """).andExpect(status().isCreated()).andExpect(jsonPath("$.data.versionNo").value(2)));
    mvc.perform(post("/api/salary-rules/{id}/enable", sewRuleV2)).andExpect(status().isOk());
    assertThat(bool("SELECT enabled FROM salary_rule WHERE id=?", sewRule)).isFalse();
    calculate(PERIOD).andExpect(status().isOk()).andExpect(jsonPath("$.data.settledCount").value(0));
    assertThat(count("SELECT salary_rule_id FROM salary_settlement WHERE production_report_id=?", sewReport))
        .isEqualTo(sewRule);
  }

  // ---------------------------------------------------------------- helpers

  private long submitTask(long orderId) throws Exception {
    return id(taskRequest(orderId).andExpect(status().isCreated()));
  }

  private ResultActions taskRequest(long orderId) throws Exception {
    return json(post("/api/scheduling-tasks").header("Idempotency-Key", "e2e-" + UUID.randomUUID()), """
        {"workOrderIds":[%d],"planStartTime":"2026-12-01T08:00:00","planEndTime":"2026-12-05T08:00:00",
         "strategyType":"HYBRID_EDD_SPT",
         "strategyParams":{"priorityFirst":true,"dueDateToleranceMinutes":0,"setupPenaltyMinutes":10,
                           "balanceLoad":true,"minimizeIdle":true},
         "remark":"E2E 全链路"}
        """.formatted(orderId));
  }

  private ResultActions report(long dispatchId, int qty, int good, int defect, String start, String end,
      String hours, boolean abnormal, String desc) throws Exception {
    return json(post("/api/production-reports"), """
        {"workDispatchId":%d,"actualStartTime":"%s","actualEndTime":"%s","actualWorkHours":%s,
         "reportQty":%d,"qualifiedQty":%d,"defectQty":%d,"abnormalFlag":%s,"abnormalDesc":%s}
        """.formatted(dispatchId, start, end, hours, qty, good, defect, abnormal,
        desc == null ? "null" : "\"" + desc + "\""));
  }

  private ResultActions audit(long reportId, String result) throws Exception {
    return json(post("/api/production-reports/{id}/audit", reportId), """
        {"auditStatus":"%s","auditedBy":"班组长","auditComment":"E2E 审核"}
        """.formatted(result));
  }

  private ResultActions calculate(String period) throws Exception {
    return json(post("/api/salary-settlements/calculate"), """
        {"settlePeriod":"%s"}
        """.formatted(period));
  }

  /** 以需求量为可用库存，可让某一物料少 shortBy。 */
  private static String stocks(Map<String, BigDecimal> required, String shortMaterial, BigDecimal shortBy) {
    return required.entrySet().stream()
        .map(e -> "{\"materialCode\":\"%s\",\"availableQty\":%s}".formatted(e.getKey(),
            e.getKey().equals(shortMaterial) ? e.getValue().subtract(shortBy).toPlainString()
                : e.getValue().toPlainString()))
        .collect(Collectors.joining(",", "{\"availableStocks\":[", "]}"));
  }

  private static long dispatchOf(String publishBody, String operationCode) {
    List<Number> ids = JsonPath.read(publishBody,
        "$.data.dispatches[?(@.operationCode == '" + operationCode + "')].id");
    assertThat(ids).hasSize(1);
    return ids.get(0).longValue();
  }

  private static long workerOf(String publishBody, String operationCode) {
    List<Number> ids = JsonPath.read(publishBody,
        "$.data.dispatches[?(@.operationCode == '" + operationCode + "')].workerId");
    return ids.get(0).longValue();
  }

  private String dispatchStatus(long id) {
    return jdbc.queryForObject("SELECT status FROM work_dispatch WHERE id=?", String.class, id);
  }

  private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
    return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private static long id(ResultActions result) throws Exception {
    Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
    return id.longValue();
  }

  private static BigDecimal dec(Object value) {
    return new BigDecimal(value.toString());
  }

  private boolean bool(String sql, Object... args) {
    return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, args));
  }

  private long count(String sql, Object... args) {
    return jdbc.queryForObject(sql, Long.class, args);
  }
}
