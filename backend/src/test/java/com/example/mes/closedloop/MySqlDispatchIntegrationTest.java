package com.example.mes.closedloop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.mes.scheduling.dto.OperationRequest;
import com.example.mes.scheduling.dto.SchedulingTaskRequest;
import com.example.mes.scheduling.dto.StrategyParams;
import com.example.mes.scheduling.dto.WorkOrderRequest;
import com.example.mes.scheduling.enums.WorkOrderStatus;
import com.example.mes.scheduling.service.OperationService;
import com.example.mes.scheduling.service.SchedulingExecutionService;
import com.example.mes.scheduling.service.SchedulingTaskService;
import com.example.mes.scheduling.service.WorkOrderService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 真实 MySQL 全链路：建工单 → 提交排产任务 → 执行实验三排产算法 → 发布 → 派工单状态流转。
 * 与实验三 MySqlIntegrationTest 一样需显式开启：MES_TEST_MYSQL=true（CI 的 db-scripts Job 中执行）。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@EnabledIfEnvironmentVariable(named = "MES_TEST_MYSQL", matches = "true")
class MySqlDispatchIntegrationTest {
  @Autowired WorkOrderService orders;
  @Autowired OperationService operations;
  @Autowired SchedulingTaskService tasks;
  @Autowired SchedulingExecutionService execution;
  @Autowired JdbcTemplate jdbc;
  @Autowired TestRestTemplate http;

  @Test
  @SuppressWarnings("unchecked")
  void executePublishAndDispatchOnRealMySql() {
    String tag = "JUNIT-PUB-" + UUID.randomUUID().toString().substring(0, 8);
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 8, 0);
    var order = orders.create(new WorkOrderRequest(tag, "发布测试箱包", 10, 5, start.plusDays(3),
        true, WorkOrderStatus.RELEASED, "F-001"));
    var cut = operations.create(new OperationRequest(order.getId(), "CUT", "裁剪", 1,
        new BigDecimal("30.000"), null, "CUT"));
    operations.create(new OperationRequest(order.getId(), "SEW", "缝纫", 2,
        new BigDecimal("45.000"), cut.getId(), "SEW"));
    var task = tasks.submit("pub-" + UUID.randomUUID(), new SchedulingTaskRequest(
        List.of(order.getId()), null, null, null, null, start, start.plusDays(4),
        "HYBRID_EDD_SPT", new StrategyParams(true, 0, 10, true, true), "发布测试"));
    long taskId = ((Number) task.get("id")).longValue();
    var executed = execution.execute(taskId);
    assertEquals("FEASIBLE", executed.result().schedulingStatus(), "演示资源应能排下两道工序");
    long scheduled = executed.result().details().stream()
        .filter(d -> "SCHEDULED".equals(d.getSchedulingStatus())).count();

    var published = http.postForEntity("/api/scheduling-tasks/" + taskId + "/publish", null, Map.class);
    assertEquals(201, published.getStatusCode().value());
    Map<String, Object> data = (Map<String, Object>) published.getBody().get("data");
    assertEquals("PUBLISHED", data.get("schedulingStatus"));
    assertEquals((int) scheduled, ((Number) data.get("dispatchCount")).intValue());
    var dispatches = (List<Map<String, Object>>) data.get("dispatches");
    for (var d : dispatches) {
      assertEquals("DISPATCHED", d.get("status"));
      assertEquals(10, ((Number) d.get("dispatchQty")).intValue());
      assertEquals(tag.toUpperCase(java.util.Locale.ROOT), d.get("orderNo")); // 工单号保存时转大写
      assertEquals("F-001", d.get("productCode"));
    }

    var again = http.postForEntity("/api/scheduling-tasks/" + taskId + "/publish", null, Map.class);
    assertEquals(409, again.getStatusCode().value());
    assertEquals("ALREADY_PUBLISHED", again.getBody().get("code"));
    assertEquals(scheduled, (long) jdbc.queryForObject(
        "SELECT COUNT(*) FROM work_dispatch WHERE work_order_id=?", Long.class, order.getId()));

    long dispatchId = ((Number) dispatches.get(0).get("id")).longValue();
    var headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    var moved = http.exchange("/api/dispatches/" + dispatchId + "/status", HttpMethod.PATCH,
        new HttpEntity<>("{\"status\":\"IN_PROGRESS\"}", headers), Map.class);
    assertEquals(200, moved.getStatusCode().value());
    assertEquals("IN_PROGRESS", ((Map<String, Object>) moved.getBody().get("data")).get("status"));
  }
}
