package com.example.mes.closedloop;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * 种子库（04 第四/五段，ADR-015）：三款成品可选、期初库存让常规工单建单即齐套，
 * 超大单按实时库存判缺料；不同产品的齐套工单可以混排。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MultiProductSeedApiTest {
  @Autowired WebApplicationContext context;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @Test
  void threeFinishedProductsWithMultiLevelBomAreSelectable() throws Exception {
    mvc.perform(get("/api/v1/materials").param("materialGroup", "F").param("page", "1").param("size", "10"))
        .andExpect(jsonPath("$.data.total").value(3))
        .andExpect(jsonPath("$.data.records[*].materialCode").value(org.hamcrest.Matchers.contains("F-001", "F-002", "F-003")));
    mvc.perform(get("/api/v1/boms/F-002/tree"))
        .andExpect(jsonPath("$.data.children[?(@.materialCode == 'G-006')].children[*].materialCode")
            .value(org.hamcrest.Matchers.hasItem("M06-009")));
    mvc.perform(get("/api/v1/boms/F-003/tree"))
        .andExpect(jsonPath("$.data.children[?(@.materialCode == 'G-010')].children[*].materialCode")
            .value(org.hamcrest.Matchers.hasItem("M04-002")));
  }

  @Test
  void regularOrdersAreKittedOnCreationAndMixedProductsCanBeScheduled() throws Exception {
    long trolley = created(create("WO-MP-002", "F-002", 120)
        .andExpect(jsonPath("$.data.steps.length()").value(6))
        .andExpect(jsonPath("$.data.workOrder.materialReady").value(true))
        .andExpect(jsonPath("$.data.kitting.kittingPassed").value(true)));
    long sling = created(create("WO-MP-003", "F-003", 100)
        .andExpect(jsonPath("$.data.workOrder.materialReady").value(true)));

    // 超大单：F-001 单件车缝线约 428 米，600 件超过期初 215000 米 → 建单即判缺料
    create("WO-MP-BIG", "F-001", 600)
        .andExpect(jsonPath("$.data.workOrder.materialReady").value(false))
        .andExpect(jsonPath("$.data.kitting.kittingPassed").value(false))
        .andExpect(jsonPath("$.data.kitting.items[?(@.materialCode == 'M08-001')].shortageQty")
            .value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.greaterThan(0.0))));

    String task = json(post("/api/scheduling-tasks").header("Idempotency-Key", "mp-" + UUID.randomUUID()), """
        {"workOrderIds":[%d,%d],"planStartTime":"2026-12-01T08:00:00","planEndTime":"2026-12-10T08:00:00",
         "strategyType":"HYBRID_EDD_SPT",
         "strategyParams":{"priorityFirst":true,"dueDateToleranceMinutes":0,"setupPenaltyMinutes":10,
                           "balanceLoad":true,"minimizeIdle":true}}
        """.formatted(trolley, sling))
        .andExpect(status().isCreated())
        .andReturn().getResponse().getContentAsString();
    long taskId = ((Number) JsonPath.read(task, "$.data.id")).longValue();
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", taskId))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.result.schedulingStatus").value("FEASIBLE"));
  }

  /** 回归（ADR-016）：班次覆盖整个 12 月后，以“当前日期”12-09~12-14 为窗口排新建工单，6 道工序全部排入。 */
  @Test
  void newOrderIsSchedulableInMidDecemberWindow() throws Exception {
    long id = created(json(post("/api/work-orders/with-routing"), """
        {"orderNo":"WO-MP-MID","productCode":"F-001","quantity":100,"priority":3,"dueDate":"2026-12-14T17:00:00"}
        """).andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.workOrder.materialReady").value(true))
        .andExpect(jsonPath("$.data.steps[*].operationCode")
            .value(org.hamcrest.Matchers.contains("CUT", "SEW", "GLUE", "ASSEMBLE", "QC", "PACK"))));
    String task = json(post("/api/scheduling-tasks").header("Idempotency-Key", "mid-" + UUID.randomUUID()), """
        {"workOrderIds":[%d],"planStartTime":"2026-12-09T08:00:00","planEndTime":"2026-12-14T17:00:00",
         "strategyType":"HYBRID_EDD_SPT",
         "strategyParams":{"priorityFirst":true,"dueDateToleranceMinutes":0,"setupPenaltyMinutes":10,
                           "balanceLoad":true,"minimizeIdle":true}}
        """.formatted(id))
        .andExpect(status().isCreated())
        .andReturn().getResponse().getContentAsString();
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", ((Number) JsonPath.read(task, "$.data.id")).longValue()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.result.schedulingStatus").value("FEASIBLE"))
        .andExpect(jsonPath("$.data.result.details.length()").value(6))
        .andExpect(jsonPath("$.data.result.details[?(@.startTime < '2026-12-09')]").isEmpty());
  }

  private ResultActions create(String orderNo, String productCode, int qty) throws Exception {
    return json(post("/api/work-orders/with-routing"), """
        {"orderNo":"%s","productCode":"%s","quantity":%d,"priority":3,"dueDate":"2026-12-08T17:00:00"}
        """.formatted(orderNo, productCode, qty)).andExpect(status().isCreated());
  }

  private static long created(ResultActions result) throws Exception {
    return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.workOrder.id")).longValue();
  }

  private ResultActions json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String body)
      throws Exception {
    return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(body));
  }
}
