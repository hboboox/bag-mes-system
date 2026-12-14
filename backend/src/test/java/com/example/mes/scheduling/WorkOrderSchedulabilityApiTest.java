package com.example.mes.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

/** 工单查询返回"可排产"判定（与创建排产任务准入同口径），列表按创建时间倒序。H2，事务回滚。 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class WorkOrderSchedulabilityApiTest {
  @Autowired WebApplicationContext context;
  @Autowired JdbcTemplate jdbc;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @Test
  void scheduledAndReservedOrdersAreNotSchedulable() throws Exception {
    long scheduled = order(true, "RELEASED");
    long reserved = order(true, "RELEASED");
    long free = order(true, "RELEASED");
    long shortOrder = order(false, "RELEASED");
    long draft = order(true, "DRAFT");

    long done = task(scheduled);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", done)).andExpect(status().isCreated());
    long pending = task(reserved);
    String pendingNo = jdbc.queryForObject("SELECT task_no FROM scheduling_task WHERE id=?", String.class, pending);

    expect(scheduled, false, "SCHEDULED");
    expect(reserved, false, "IN_TASK")
        .andExpect(jsonPath("$.data.reservedTaskNo").value(pendingNo))
        .andExpect(jsonPath("$.data.reservedTaskStatus").value("PENDING"));
    expect(free, true, null);
    expect(shortOrder, false, "MATERIAL_SHORT");
    expect(draft, false, "NOT_RELEASED");

    // 已排产工单不能再选入新任务（前端禁用的依据与后端准入一致）
    createTask(scheduled).andExpect(status().isConflict());

    // 取消待执行任务后释放占用，工单恢复可选
    json(patch("/api/scheduling-tasks/{id}/status", pending), "{\"status\":\"CANCELLED\"}")
        .andExpect(status().isOk());
    expect(reserved, true, null);
  }

  @Test
  void listPutsNewestOrdersFirst() throws Exception {
    long older = order(true, "RELEASED");
    long newer = order(true, "RELEASED");
    String body = mvc.perform(get("/api/work-orders").param("limit", "200"))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    List<Number> ids = JsonPath.read(body, "$.data[*].id");
    assertThat(ids.get(0).longValue()).isEqualTo(newer);
    assertThat(ids.get(1).longValue()).isEqualTo(older);
    List<Object> flags = JsonPath.read(body, "$.data[*].schedulable");
    assertThat(flags).hasSameSizeAs(ids).doesNotContainNull();
  }

  // ---------------------------------------------------------------- helpers

  private ResultActions expect(long order, boolean schedulable, String reason) throws Exception {
    ResultActions r = mvc.perform(get("/api/work-orders/{id}", order)).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.schedulable").value(schedulable));
    return reason == null
        ? r.andExpect(jsonPath("$.data.unschedulableReason").doesNotExist())
        : r.andExpect(jsonPath("$.data.unschedulableReason").value(reason));
  }

  private long order(boolean materialReady, String status) throws Exception {
    String no = "SA-" + UUID.randomUUID().toString().substring(0, 8);
    long id = id(json(post("/api/work-orders"), """
        {"orderNo":"%s","productName":"可排产判定","quantity":10,"priority":3,"dueDate":"2026-12-05T17:00:00",
         "materialReady":%s,"status":"%s"}
        """.formatted(no, materialReady, status)).andExpect(status().isCreated()));
    json(post("/api/operations"), """
        {"workOrderId":%d,"operationCode":"CUT","operationName":"裁剪","sequenceNo":1,
         "standardProcessingTime":30.000,"predecessorOperationId":null,"requiredSkillCode":"CUT"}
        """.formatted(id)).andExpect(status().isCreated());
    return id;
  }

  private ResultActions createTask(long order) throws Exception {
    return json(post("/api/scheduling-tasks").header("Idempotency-Key", "sa-" + UUID.randomUUID()), """
        {"workOrderIds":[%d],"planStartTime":"2026-12-01T08:00:00","planEndTime":"2026-12-05T17:00:00",
         "strategyType":"HYBRID_EDD_SPT",
         "strategyParams":{"priorityFirst":true,"dueDateToleranceMinutes":0,"setupPenaltyMinutes":10,
                           "balanceLoad":true,"minimizeIdle":true}}
        """.formatted(order));
  }

  private long task(long order) throws Exception {
    return id(createTask(order).andExpect(status().isCreated()));
  }

  private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
    return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private static long id(ResultActions result) throws Exception {
    Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id");
    return id.longValue();
  }
}
