package com.example.mes.closedloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.Map;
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

/** 新建工单自动生成 6 道工序、工艺路线查询、物料入库/盘点与基于库存台账的齐套校验。 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class WorkOrderRoutingStockApiTest {
  @Autowired WebApplicationContext context;
  @Autowired JdbcTemplate jdbc;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
    // 种子库带期初库存（04 第五段）；本类清空台账从零演示缺料 → 入库闭环，事务结束回滚
    jdbc.update("DELETE FROM mes_material_stock");
  }

  @Test
  void createsReleasedOrderWithSixChainedOperationsAndShortMaterial() throws Exception {
    String body = create("wo-t-001", 100).andExpect(status().isCreated())
        .andExpect(jsonPath("$.code").value("OK"))
        .andExpect(jsonPath("$.data.workOrder.orderNo").value("WO-T-001"))
        .andExpect(jsonPath("$.data.workOrder.productCode").value("F-001"))
        .andExpect(jsonPath("$.data.workOrder.productName").value("城市通勤双肩包20L"))
        .andExpect(jsonPath("$.data.workOrder.status").value("RELEASED"))
        .andExpect(jsonPath("$.data.workOrder.materialReady").value(false))
        .andExpect(jsonPath("$.data.steps", hasSize(6)))
        .andExpect(jsonPath("$.data.steps[0].operationCode").value("CUT"))
        .andExpect(jsonPath("$.data.steps[0].predecessorOperationId").value(nullValue()))
        .andExpect(jsonPath("$.data.steps[1].operationName").value("缝纫"))
        .andExpect(jsonPath("$.data.steps[1].batchMinutes").value(150.0))
        .andExpect(jsonPath("$.data.steps[1].unitMinutes").value(1.5))
        .andExpect(jsonPath("$.data.steps[1].predecessorName").value("裁剪"))
        .andExpect(jsonPath("$.data.steps[5].operationCode").value("PACK"))
        .andExpect(jsonPath("$.data.steps[5].status").value("NOT_SCHEDULED"))
        .andReturn().getResponse().getContentAsString();

    List<Integer> ids = JsonPath.read(body, "$.data.steps[*].id");
    List<Integer> preds = JsonPath.read(body, "$.data.steps[1:].predecessorOperationId");
    assertThat(preds).containsExactlyElementsOf(ids.subList(0, 5));

    long orderId = ((Number) JsonPath.read(body, "$.data.workOrder.id")).longValue();
    mvc.perform(get("/api/work-orders/{id}/routing", orderId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.steps", hasSize(6)))
        .andExpect(jsonPath("$.data.steps[4].operationName").value("质检"));
  }

  @Test
  void rejectsDuplicateOrderUnknownProductAndProductWithoutBom() throws Exception {
    create("WO-T-DUP", 10).andExpect(status().isCreated());
    create("wo-t-dup", 10).andExpect(status().isConflict());
    json(post("/api/work-orders/with-routing"), order("WO-T-X1", "F-999", 10)).andExpect(status().isBadRequest());
    json(post("/api/work-orders/with-routing"), order("WO-T-X2", "M05-002", 10)).andExpect(status().isConflict());
    json(post("/api/work-orders/with-routing"), """
        {"orderNo":"WO-T-X3","productCode":"F-001","quantity":10,"priority":6,"dueDate":"2026-12-20T17:00:00"}
        """).andExpect(status().isBadRequest());
  }

  @Test
  void stockInboundAccumulatesAndSetOverwrites() throws Exception {
    stock("M05-002", "IN", "10").andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(true))
        .andExpect(jsonPath("$.data.stockQty").value(10.0));
    stock("M05-002", "IN", "5.5").andExpect(jsonPath("$.data.stockQty").value(15.5));
    stock("M05-002", "SET", "3").andExpect(jsonPath("$.data.stockQty").value(3.0))
        .andExpect(jsonPath("$.data.lastChange").value(-12.5));
    stock("M05-002", "IN", "0").andExpect(jsonPath("$.status").value(false));
    stock("M05-002", "OUT", "1").andExpect(status().isBadRequest());
    stock("NOPE-001", "IN", "1").andExpect(jsonPath("$.status").value(false))
        .andExpect(jsonPath("$.code").value(404));
    mvc.perform(get("/api/v1/materials/stocks").param("codes", "M05-002"))
        .andExpect(jsonPath("$.data", hasSize(1)))
        .andExpect(jsonPath("$.data[0].stockQty").value(3.0));
  }

  @Test
  void kittingWithoutSnapshotReadsLedgerAndPassesAfterInbound() throws Exception {
    String created = create("WO-T-KIT", 2).andReturn().getResponse().getContentAsString();
    long orderId = ((Number) JsonPath.read(created, "$.data.workOrder.id")).longValue();

    mvc.perform(post("/api/work-orders/{id}/kitting-check", orderId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.kittingPassed").value(false));

    String req = mvc.perform(get("/api/work-orders/{id}/bom-requirements", orderId))
        .andReturn().getResponse().getContentAsString();
    List<Map<String, Object>> purchased = JsonPath.read(req, "$.data.requirements[?(@.procurementType == '外购')]");
    assertThat(purchased).isNotEmpty();
    for (Map<String, Object> r : purchased) {
      stock((String) r.get("materialCode"), "IN", r.get("requiredQty").toString()).andExpect(jsonPath("$.status").value(true));
    }

    json(post("/api/work-orders/{id}/kitting-check", orderId), "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.kittingPassed").value(true));
    assertThat(jdbc.queryForObject("SELECT material_ready FROM work_order WHERE id=?", Boolean.class, orderId)).isTrue();
  }

  @Test
  void corsAllowsPatchFromViteDevServer() throws Exception {
    // 浏览器经 Vite 代理调用时保留 Origin；缺少 PATCH 会返回 403 Invalid CORS request（QA 阻断一）
    for (String origin : List.of("http://localhost:5173", "http://127.0.0.1:5173")) {
      mvc.perform(options("/api/v1/materials/M05-002/stock")
              .header("Origin", origin)
              .header("Access-Control-Request-Method", "PATCH")
              .header("Access-Control-Request-Headers", "content-type"))
          .andExpect(status().isOk())
          .andExpect(header().string("Access-Control-Allow-Origin", origin))
          .andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString("PATCH")));
    }
    json(patch("/api/v1/materials/{code}/stock", "M05-002").header("Origin", "http://localhost:5173"),
        "{\"mode\":\"IN\",\"qty\":1}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(true));
    json(patch("/api/dispatches/{id}/status", 999999).header("Origin", "http://localhost:5173"),
        "{\"status\":\"IN_PROGRESS\"}")
        .andExpect(status().isNotFound()); // 过了 CORS，进入业务层才返回 404
    mvc.perform(options("/api/v1/materials/M05-002/stock")
            .header("Origin", "http://evil.example")
            .header("Access-Control-Request-Method", "PATCH"))
        .andExpect(status().isForbidden());
  }

  @Test
  void stockDropDowngradesReadyOrderAndSchedulingRechecksLiveStock() throws Exception {
    long orderId = readyOrder("WO-T-DROP", 2);
    String orderNo = "WO-T-DROP";

    // 盘点把一种外购料调成 0：已齐套未排产的工单自动降级为缺料，并在响应里列出
    String code = jdbc.queryForObject("SELECT MIN(material_code) FROM mes_material_stock", String.class);
    stock(code, "SET", "0").andExpect(jsonPath("$.status").value(true))
        .andExpect(jsonPath("$.data.downgradedOrders", org.hamcrest.Matchers.hasItem(orderNo)));
    assertThat(jdbc.queryForObject("SELECT material_ready FROM work_order WHERE id=?", Boolean.class, orderId)).isFalse();

    // 即使齐套标记被旧值留成 true（模拟绕过），提交排产也按实时库存拦截
    jdbc.update("UPDATE work_order SET material_ready=TRUE WHERE id=?", orderId);
    task(orderId).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"))
        .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("按实时库存缺料")));

    // 入库补足后不会自动升级，需重新齐套；齐套后可提交
    stock(code, "IN", "1000").andExpect(jsonPath("$.data.downgradedOrders", hasSize(0)));
    json(post("/api/work-orders/{id}/kitting-check", orderId), "{}").andExpect(jsonPath("$.data.kittingPassed").value(true));
    String created = task(orderId).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    long taskId = ((Number) JsonPath.read(created, "$.data.id")).longValue();

    // 提交后、执行前库存又被清零：执行阶段同样复核
    stock(code, "SET", "0");
    jdbc.update("UPDATE work_order SET material_ready=TRUE WHERE id=?", orderId);
    mvc.perform(post("/api/scheduling-tasks/{id}/execute", taskId))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("按实时库存缺料")));
  }

  @Test
  void newOrderIsKittedOnCreationWhenStockAlreadySuffices() throws Exception {
    readyOrder("WO-T-FIRST", 2); // 入库到恰好满足 2 件
    create("WO-T-SECOND", 2).andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.workOrder.materialReady").value(true))
        .andExpect(jsonPath("$.data.kitting.kittingPassed").value(true));
    create("WO-T-THIRD", 3).andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.workOrder.materialReady").value(false))
        .andExpect(jsonPath("$.data.kitting.kittingPassed").value(false))
        .andExpect(jsonPath("$.data.kitting.items[?(@.shortageQty > 0)]").isNotEmpty());
  }

  /** 新建工单 → 按需求入库 → 齐套校验通过，返回工单 id。 */
  private long readyOrder(String orderNo, int qty) throws Exception {
    String created = create(orderNo, qty).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    long orderId = ((Number) JsonPath.read(created, "$.data.workOrder.id")).longValue();
    String req = mvc.perform(get("/api/work-orders/{id}/bom-requirements", orderId))
        .andReturn().getResponse().getContentAsString();
    List<Map<String, Object>> purchased = JsonPath.read(req, "$.data.requirements[?(@.procurementType == '外购')]");
    for (Map<String, Object> r : purchased) {
      stock((String) r.get("materialCode"), "SET", r.get("requiredQty").toString());
    }
    json(post("/api/work-orders/{id}/kitting-check", orderId), "{}")
        .andExpect(jsonPath("$.data.kittingPassed").value(true));
    return orderId;
  }

  private ResultActions task(long orderId) throws Exception {
    return json(post("/api/scheduling-tasks").header("Idempotency-Key", "stock-" + UUID.randomUUID()), """
        {"workOrderIds":[%d],"planStartTime":"2026-12-01T08:00:00","planEndTime":"2026-12-05T08:00:00",
         "strategyType":"HYBRID_EDD_SPT",
         "strategyParams":{"priorityFirst":true,"dueDateToleranceMinutes":0,"setupPenaltyMinutes":10,
                           "balanceLoad":true,"minimizeIdle":true}}
        """.formatted(orderId));
  }

  private ResultActions create(String orderNo, int qty) throws Exception {
    return json(post("/api/work-orders/with-routing"), order(orderNo, "f-001", qty));
  }

  private static String order(String orderNo, String productCode, int qty) {
    return """
        {"orderNo":"%s","productCode":"%s","quantity":%d,"priority":3,"dueDate":"2026-12-20T17:00:00"}
        """.formatted(orderNo, productCode, qty);
  }

  private ResultActions stock(String code, String mode, String qty) throws Exception {
    return json(patch("/api/v1/materials/{code}/stock", code), """
        {"mode":"%s","qty":%s,"remark":"测试"}
        """.formatted(mode, qty));
  }

  private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
    return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
  }
}
