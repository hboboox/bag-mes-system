package com.example.mes.closedloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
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
