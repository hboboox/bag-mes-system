package com.example.mes.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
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
 * 排产硬约束与策略对比（H2，事务回滚）。演示资源：每类工序 1 台设备 + 1 名操作工，
 * 班次 2026-12-01 至 12-05 每天 08:00—17:00；DEMO-EQ-007 为检修中的缝纫机。
 * 工序 standardProcessingTime 为整批总分钟数（实验二约定）。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SchedulingConstraintApiTest {
  @Autowired WebApplicationContext context;
  @Autowired JdbcTemplate jdbc;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  /** 正常 + 软约束：急单（高优先级、早交期、短工时）在 HYBRID_EDD_SPT 下先排，FIFO 按创建顺序导致急单超期。 */
  @Test
  void hybridStrategyMeetsRushDueDateWhereFifoFails() throws Exception {
    long longOrder = order("长单", 1, "2026-12-01T17:00:00");
    operation(longOrder, "CUT", 1, "300.000", null);
    long rushOrder = order("急单", 5, "2026-12-01T10:00:00");
    operation(rushOrder, "CUT", 1, "60.000", null);
    long task = task("2026-12-01T08:00:00", "2026-12-02T08:00:00", longOrder, rushOrder);

    String body = mvc.perform(post("/api/scheduling-tasks/{id}/compare", task))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.recommended.strategy").value("HYBRID_EDD_SPT"))
        .andExpect(jsonPath("$.data.recommended.schedulingStatus").value("FEASIBLE"))
        .andExpect(jsonPath("$.data.baseline.strategy").value("FIFO"))
        .andExpect(jsonPath("$.data.baseline.schedulingStatus").value("INFEASIBLE"))
        .andReturn().getResponse().getContentAsString();

    // 推荐策略：急单 08:00—09:00；长单换产品需 10 分钟换线间隔，09:10 开工，14:10 完工
    assertThat(first(body, "recommended", rushOrder, "startTime")).startsWith("2026-12-01T08:00");
    assertThat(first(body, "recommended", rushOrder, "allocationReason")).contains("HYBRID_EDD_SPT; priority=5");
    assertThat(first(body, "recommended", longOrder, "startTime")).startsWith("2026-12-01T09:10");
    assertThat(first(body, "recommended", longOrder, "endTime")).startsWith("2026-12-01T14:10");
    // FIFO 基线：长单先占设备，急单在交期前找不到空档
    assertThat(first(body, "baseline", rushOrder, "schedulingStatus")).isEqualTo("CONFLICT");
    assertThat(first(body, "baseline", rushOrder, "conflictReason")).isEqualTo("NO_SLOT_BEFORE_DUE_DATE");
    // 对比只预览，不写结果，任务仍待执行
    assertThat(count("SELECT COUNT(*) FROM scheduling_result WHERE task_id=?", task)).isZero();
    assertThat(jdbc.queryForObject("SELECT status FROM scheduling_task WHERE id=?", String.class, task))
        .isEqualTo("PENDING");

    mvc.perform(post("/api/scheduling-tasks/{id}/execute", task)).andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.taskStatus").value("COMPLETED"));
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", task)).andExpect(status().isConflict()); // 已执行不可重复
  }

  /** 异常：唯一可用缝纫机进入维护（另一台本来就在检修），缝纫无合格资源，后道工序连带未分配，结果不可发布。 */
  @Test
  void equipmentUnderMaintenanceLeavesOperationUnassignedAndBlocksPublish() throws Exception {
    jdbc.update("UPDATE equipment SET status='MAINTENANCE' WHERE equipment_code='DEMO-EQ-002'");
    long order = order("维护测试", 3, "2026-12-05T17:00:00");
    long cut = operation(order, "CUT", 1, "60.000", null);
    long sew = operation(order, "SEW", 2, "60.000", cut);
    operation(order, "GLUE", 3, "30.000", sew);
    long task = task("2026-12-01T08:00:00", "2026-12-05T17:00:00", order);

    mvc.perform(post("/api/scheduling-tasks/{id}/execute", task)).andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.result.schedulingStatus").value("INFEASIBLE"));
    assertThat(statuses(task)).containsExactly(
        "CUT:SCHEDULED:null", "SEW:CONFLICT:NO_QUALIFIED_RESOURCE_WINDOW", "GLUE:UNASSIGNED:PREDECESSOR_UNSCHEDULED");
    mvc.perform(post("/api/scheduling-tasks/{id}/publish", task)).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("RESULT_NOT_FEASIBLE"));
  }

  /** 边界：资质在 12-01 10:00 到期，只剩 2 小时窗口，3 小时缝纫排不下；资质已过期则视为无合格资源。 */
  @Test
  void workerSkillExpiryTruncatesTheWindow() throws Exception {
    jdbc.update("""
        UPDATE worker_skill SET valid_until='2026-12-01 10:00:00'
        WHERE skill_code='SEW' AND worker_id=(SELECT id FROM worker WHERE worker_code='DEMO-WORKER-2')""");
    long partly = order("资质临期", 3, "2026-12-05T17:00:00");
    operation(partly, "SEW", 1, "180.000", null);
    long shortJob = order("资质临期短单", 3, "2026-12-05T17:00:00");
    operation(shortJob, "SEW", 1, "90.000", null);
    long task = task("2026-12-01T08:00:00", "2026-12-05T17:00:00", partly, shortJob);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", task)).andExpect(status().isCreated());
    assertThat(statusOf(task, shortJob)).isEqualTo("SCHEDULED");               // 08:00—09:30 在有效期内
    assertThat(statusOf(task, partly)).isEqualTo("CONFLICT:NO_SLOT_BEFORE_DUE_DATE");

    jdbc.update("""
        UPDATE worker_skill SET valid_until='2026-11-30 23:59:59'
        WHERE skill_code='SEW' AND worker_id=(SELECT id FROM worker WHERE worker_code='DEMO-WORKER-2')""");
    long expired = order("资质过期", 3, "2026-12-05T17:00:00");
    operation(expired, "SEW", 1, "30.000", null);
    long task2 = task("2026-12-01T08:00:00", "2026-12-05T17:00:00", expired);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", task2)).andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.result.schedulingStatus").value("INFEASIBLE"));
    assertThat(statusOf(task2, expired)).isEqualTo("CONFLICT:NO_QUALIFIED_RESOURCE_WINDOW");
  }

  /** 边界：计划窗口落在班次之外（无排班）时没有资源窗口；工序不跨班次（9 小时班次排不下 10 小时工序）。 */
  @Test
  void shiftCalendarBoundsEveryOperation() throws Exception {
    // 种子班次覆盖整个 2026-12（ADR-016），班外窗口改用没有任何班次的 2027-01
    long offShift = order("班外", 3, "2027-01-12T17:00:00");
    operation(offShift, "CUT", 1, "30.000", null);
    long task = task("2027-01-10T08:00:00", "2027-01-12T17:00:00", offShift);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", task)).andExpect(status().isCreated());
    assertThat(statusOf(task, offShift)).isEqualTo("CONFLICT:NO_QUALIFIED_RESOURCE_WINDOW");

    long tooLong = order("超班次", 3, "2026-12-05T17:00:00");
    operation(tooLong, "PACK", 1, "600.000", null);
    long task2 = task("2026-12-01T08:00:00", "2026-12-05T17:00:00", tooLong);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", task2)).andExpect(status().isCreated());
    assertThat(statusOf(task2, tooLong)).isEqualTo("CONFLICT:NO_SLOT_BEFORE_DUE_DATE");
  }

  /** 资源互斥：已发布结果占用设备，后续任务从占用结束（含换线间隔）后开始。 */
  @Test
  void publishedResultKeepsOccupyingResources() throws Exception {
    long first = order("先发布", 3, "2026-12-05T17:00:00");
    operation(first, "QC", 1, "120.000", null);
    long t1 = task("2026-12-01T08:00:00", "2026-12-05T17:00:00", first);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", t1)).andExpect(status().isCreated());
    mvc.perform(post("/api/scheduling-tasks/{id}/publish", t1)).andExpect(status().isCreated());

    long second = order("后排入", 3, "2026-12-05T17:00:00");
    operation(second, "QC", 1, "60.000", null);
    long t2 = task("2026-12-01T08:00:00", "2026-12-05T17:00:00", second);
    String body = mvc.perform(post("/api/scheduling-tasks/{id}/execute", t2)).andExpect(status().isCreated())
        .andReturn().getResponse().getContentAsString();
    assertThat((String) JsonPath.read(body, "$.data.result.details[0].startTime")).startsWith("2026-12-01T10:10");
  }

  // ---------------------------------------------------------------- helpers

  private long order(String product, int priority, String due) throws Exception {
    String no = "SC-" + UUID.randomUUID().toString().substring(0, 8);
    return id(json(post("/api/work-orders"), """
        {"orderNo":"%s","productName":"%s","quantity":10,"priority":%d,"dueDate":"%s",
         "materialReady":true,"status":"RELEASED"}
        """.formatted(no, product, priority, due)).andExpect(status().isCreated()));
  }

  private long operation(long order, String code, int seq, String minutes, Long predecessor) throws Exception {
    return id(json(post("/api/operations"), """
        {"workOrderId":%d,"operationCode":"%s","operationName":"%s","sequenceNo":%d,
         "standardProcessingTime":%s,"predecessorOperationId":%s,"requiredSkillCode":"%s"}
        """.formatted(order, code, code, seq, minutes, predecessor, code)).andExpect(status().isCreated()));
  }

  private long task(String start, String end, long... orders) throws Exception {
    String ids = java.util.Arrays.stream(orders).mapToObj(Long::toString)
        .collect(java.util.stream.Collectors.joining(","));
    return id(json(post("/api/scheduling-tasks").header("Idempotency-Key", "sc-" + UUID.randomUUID()), """
        {"workOrderIds":[%s],"planStartTime":"%s","planEndTime":"%s","strategyType":"HYBRID_EDD_SPT",
         "strategyParams":{"priorityFirst":true,"dueDateToleranceMinutes":0,"setupPenaltyMinutes":10,
                           "balanceLoad":true,"minimizeIdle":true}}
        """.formatted(ids, start, end)).andExpect(status().isCreated()));
  }

  private static String first(String body, String run, long order, String field) {
    List<Object> values = JsonPath.read(body,
        "$.data." + run + ".details[?(@.workOrderId == " + order + ")]." + field);
    return String.valueOf(values.get(0));
  }

  private List<String> statuses(long task) {
    return jdbc.queryForList("""
        SELECT CONCAT(o.operation_code, ':', d.scheduling_status, ':', COALESCE(d.conflict_reason, 'null'))
        FROM scheduling_result_detail d JOIN scheduling_result r ON r.id=d.result_id
        JOIN operation o ON o.id=d.operation_id WHERE r.task_id=? ORDER BY o.sequence_no""", String.class, task);
  }

  private String statusOf(long task, long order) {
    return jdbc.queryForObject("""
        SELECT CASE WHEN d.conflict_reason IS NULL THEN d.scheduling_status
                    ELSE CONCAT(d.scheduling_status, ':', d.conflict_reason) END
        FROM scheduling_result_detail d JOIN scheduling_result r ON r.id=d.result_id
        WHERE r.task_id=? AND d.work_order_id=?""", String.class, task, order);
  }

  private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
    return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private static long id(ResultActions result) throws Exception {
    Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
    return id.longValue();
  }

  private long count(String sql, Object... args) {
    return jdbc.queryForObject(sql, Long.class, args);
  }
}
