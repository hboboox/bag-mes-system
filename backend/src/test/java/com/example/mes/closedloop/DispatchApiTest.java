package com.example.mes.closedloop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * 排产结果发布与车间派工接口（H2）。排产结果直接写库构造，排产算法本身由实验三 MySqlIntegrationTest 覆盖；
 * 真实 “执行排产 → 发布” 全链路见 MySqlDispatchIntegrationTest（CI 的 MySQL 上执行）。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DispatchApiTest {

    @Autowired
    private WebApplicationContext wac;
    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;
    private long orderId;
    private long cutWorker;
    private long sewWorker;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(wac).build();
        orderId = id("SELECT id FROM work_order WHERE order_no='DEMO-BAG-001'");
        cutWorker = id("SELECT id FROM worker WHERE worker_code='DEMO-WORKER-1'");
        sewWorker = id("SELECT id FROM worker WHERE worker_code='DEMO-WORKER-2'");
    }

    @Test
    void publishFeasibleResultCreatesDispatchesForScheduledDetails() throws Exception {
        long taskId = taskWithResult("T-PUB-1", "FEASIBLE", true);

        mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.schedulingStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.dispatchCount").value(2))
                .andExpect(jsonPath("$.data.dispatches.length()").value(2))
                .andExpect(jsonPath("$.data.dispatches[0].status").value("DISPATCHED"))
                .andExpect(jsonPath("$.data.dispatches[0].dispatchQty").value(120))
                .andExpect(jsonPath("$.data.dispatches[0].orderNo").value("DEMO-BAG-001"))
                .andExpect(jsonPath("$.data.dispatches[0].productCode").value("F-001"))
                .andExpect(jsonPath("$.data.dispatches[0].operationName").value("裁剪"))
                .andExpect(jsonPath("$.data.dispatches[0].equipmentName").value("裁剪设备"))
                .andExpect(jsonPath("$.data.dispatches[0].workerName").value("模拟操作员1"))
                .andExpect(jsonPath("$.data.dispatches[1].operationName").value("缝纫"));

        assertEquals("PUBLISHED", jdbc.queryForObject(
                "SELECT r.scheduling_status FROM scheduling_result r WHERE r.task_id=?", String.class, taskId));
        // UNASSIGNED 明细不生成派工单
        assertEquals(2, dispatchCount(taskId));
    }

    @Test
    void repeatedPublishIsRejected() throws Exception {
        long taskId = taskWithResult("T-PUB-2", "FEASIBLE", true);
        mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId)).andExpect(status().isCreated());

        mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PUBLISHED"));
        assertEquals(2, dispatchCount(taskId));
    }

    @Test
    void infeasibleResultCannotBePublished() throws Exception {
        long taskId = taskWithResult("T-PUB-3", "INFEASIBLE", true);
        mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESULT_NOT_FEASIBLE"));
        assertEquals(0, dispatchCount(taskId));
        assertEquals("INFEASIBLE", jdbc.queryForObject(
                "SELECT scheduling_status FROM scheduling_result WHERE task_id=?", String.class, taskId));
    }

    @Test
    void taskWithoutResultOrUnknownTask() throws Exception {
        long taskId = taskWithResult("T-PUB-4", null, false);
        mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESULT_NOT_FOUND"));
        mvc.perform(post("/api/scheduling-tasks/{id}/publish", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void listFiltersByStatusWorkerAndWorkOrder() throws Exception {
        long taskId = taskWithResult("T-PUB-5", "FEASIBLE", true);
        mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId)).andExpect(status().isCreated());

        mvc.perform(get("/api/dispatches").param("taskId", String.valueOf(taskId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get("/api/dispatches").param("taskId", String.valueOf(taskId))
                        .param("workerId", String.valueOf(sewWorker)))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].workerCode").value("DEMO-WORKER-2"));
        mvc.perform(get("/api/dispatches").param("workOrderId", String.valueOf(orderId))
                        .param("status", "DISPATCHED").param("taskId", String.valueOf(taskId)))
                .andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get("/api/dispatches").param("status", "COMPLETED").param("taskId", String.valueOf(taskId)))
                .andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/dispatches").param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void statusFollowsLegalTransitionsOnly() throws Exception {
        long taskId = taskWithResult("T-PUB-6", "FEASIBLE", true);
        mvc.perform(post("/api/scheduling-tasks/{id}/publish", taskId)).andExpect(status().isCreated());
        long first = id("SELECT d.id FROM work_dispatch d JOIN scheduling_result_detail sd ON sd.id=d.scheduling_result_detail_id "
                + "JOIN scheduling_result r ON r.id=sd.result_id WHERE r.task_id=? ORDER BY d.plan_start_time LIMIT 1", taskId);

        change(first, "COMPLETED", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ILLEGAL_TRANSITION"));
        change(first, "IN_PROGRESS", "开工").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.remark").value("开工"));
        // 没有报工就手动完工：拦截
        change(first, "COMPLETED", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REPORT_NOT_ENOUGH"));
        change(first, "CANCELLED", null).andExpect(status().isOk());
        change(first, "IN_PROGRESS", null).andExpect(status().isConflict());
        change(first, "DONE", null).andExpect(status().isBadRequest());
        change(999999, "IN_PROGRESS", null).andExpect(status().isNotFound());

        long second = id("SELECT d.id FROM work_dispatch d JOIN scheduling_result_detail sd ON sd.id=d.scheduling_result_detail_id "
                + "JOIN scheduling_result r ON r.id=sd.result_id WHERE r.task_id=? AND d.id<>?", taskId, first);
        change(second, "CANCELLED", "设备故障").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mvc.perform(get("/api/dispatches/{id}", second))
                .andExpect(jsonPath("$.data.remark").value("设备故障"));
    }

    @Test
    void workOrderExposesOptionalProductCode() throws Exception {
        mvc.perform(get("/api/work-orders/{id}", orderId))
                .andExpect(jsonPath("$.data.productCode").value("F-001"));
        String legacy = """
                {"orderNo":"WO-LEGACY-1","productName":"旧格式工单","quantity":10,"priority":3,
                 "dueDate":"2026-12-20T17:00:00","materialReady":true,"status":"DRAFT"}""";
        mvc.perform(post("/api/work-orders").contentType(MediaType.APPLICATION_JSON).content(legacy))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.productCode").doesNotExist());
        String withCode = legacy.replace("WO-LEGACY-1", "WO-BOM-1").replace("\"status\":\"DRAFT\"",
                "\"status\":\"DRAFT\",\"productCode\":\"f-001\"");
        mvc.perform(post("/api/work-orders").contentType(MediaType.APPLICATION_JSON).content(withCode))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.productCode").value("F-001"));
    }

    @Test
    void resourcesOverviewAndAuditLogCarryTraceId() throws Exception {
        MockMvc traced = MockMvcBuilders.webAppContextSetup(wac)
                .addFilters(new com.example.mes.scheduling.config.AccessLogFilter()).build();
        var response = traced.perform(get("/api/resources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.equipment.length()").value(7))
                .andExpect(jsonPath("$.data.workers.length()").value(6))
                .andExpect(jsonPath("$.data.workers[0].skills[0].skillCode").value("CUT"))
                .andExpect(jsonPath("$.data.equipment[0].capabilities[0].operationCode").value("CUT"))
                .andReturn().getResponse();
        String trace = response.getHeader("X-Trace-Id");
        org.junit.jupiter.api.Assertions.assertNotNull(trace);
        assertEquals(1, id("SELECT COUNT(*) FROM mes_operation_log WHERE trace_id=? AND request_uri='/api/resources' "
                + "AND success=1", trace));
    }

    private ResultActions change(long id, String status, String remark) throws Exception {
        String body = remark == null ? "{\"status\":\"" + status + "\"}"
                : "{\"status\":\"" + status + "\",\"remark\":\"" + remark + "\"}";
        return mvc.perform(patch("/api/dispatches/{id}/status", id)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** 建一个已执行的任务；resultStatus 为 null 时不建结果。结果含 CUT、SEW 两条 SCHEDULED 和一条 UNASSIGNED。 */
    private long taskWithResult(String taskNo, String resultStatus, boolean withResult) {
        jdbc.update("INSERT INTO scheduling_task (task_no, request_key, active_fingerprint, strategy_type, param_snapshot, "
                + "selection_snapshot, status, plan_start_time, plan_end_time) VALUES (?, ?, NULL, 'HYBRID_EDD_SPT', "
                + "'{}', '[]', 'COMPLETED', '2026-12-01 08:00:00', '2026-12-05 17:00:00')", taskNo, "REQ-" + taskNo);
        long taskId = id("SELECT id FROM scheduling_task WHERE task_no=?", taskNo);
        if (!withResult) {
            return taskId;
        }
        jdbc.update("INSERT INTO scheduling_result (task_id, version_no, algorithm_version, input_snapshot, scheduling_status) "
                + "VALUES (?, 1, 'test', '{}', ?)", taskId, resultStatus);
        long resultId = id("SELECT id FROM scheduling_result WHERE task_id=?", taskId);
        detail(resultId, "CUT", "DEMO-EQ-001", cutWorker, "2026-12-01 08:00:00", "2026-12-01 09:30:00", "SCHEDULED");
        detail(resultId, "SEW", "DEMO-EQ-002", sewWorker, "2026-12-01 09:30:00", "2026-12-01 12:30:00", "SCHEDULED");
        jdbc.update("INSERT INTO scheduling_result_detail (result_id, work_order_id, operation_id, scheduling_status, conflict_reason) "
                + "VALUES (?, ?, ?, 'UNASSIGNED', '无可用资源')", resultId, orderId, opId("GLUE"));
        return taskId;
    }

    private void detail(long resultId, String op, String equipment, long worker, String start, String end, String st) {
        jdbc.update("INSERT INTO scheduling_result_detail (result_id, work_order_id, operation_id, equipment_id, worker_id, "
                + "start_time, end_time, scheduling_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", resultId, orderId, opId(op),
                id("SELECT id FROM equipment WHERE equipment_code=?", equipment), worker, start, end, st);
    }

    private long opId(String code) {
        return id("SELECT id FROM operation WHERE work_order_id=? AND operation_code=?", orderId, code);
    }

    private long dispatchCount(long taskId) {
        return id("SELECT COUNT(*) FROM work_dispatch d JOIN scheduling_result_detail sd ON sd.id=d.scheduling_result_detail_id "
                + "JOIN scheduling_result r ON r.id=sd.result_id WHERE r.task_id=?", taskId);
    }

    private long id(String sql, Object... args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? -1 : v;
    }
}
