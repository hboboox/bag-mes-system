package com.example.mes.scheduling;

import static org.junit.jupiter.api.Assertions.*;

import com.example.mes.scheduling.dto.*;
import com.example.mes.scheduling.enums.WorkOrderStatus;
import com.example.mes.scheduling.mapper.SchedulingTaskMapper;
import com.example.mes.scheduling.service.*;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit opt-in: real MySQL only, no in-memory database replacement. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@EnabledIfEnvironmentVariable(named = "MES_TEST_MYSQL", matches = "true")
class MySqlIntegrationTest {
  @Autowired WorkOrderService orders;
  @Autowired OperationService operations;
  @Autowired SchedulingTaskService tasks;
  @Autowired JdbcTemplate jdbc;
  @Autowired TestRestTemplate http;
  private static final AtomicBoolean failReserve = new AtomicBoolean();

  @TestConfiguration
  static class FaultInjection {
    @Bean
    @Primary
    SchedulingTaskMapper failureAwareMapper(
        @Qualifier("schedulingTaskMapper") SchedulingTaskMapper real) {
      return (SchedulingTaskMapper)
          Proxy.newProxyInstance(
              SchedulingTaskMapper.class.getClassLoader(),
              new Class<?>[] {SchedulingTaskMapper.class},
              (proxy, method, arguments) -> {
                if (method.getName().equals("reserve") && failReserve.get()) {
                  throw new IllegalStateException("JUnit injected failure after association write");
                }
                try {
                  return method.invoke(real, arguments);
                } catch (InvocationTargetException e) {
                  throw e.getCause();
                }
              });
    }
  }

  @Test
  void missingRequiredFieldsProduceStructured400() {
    var response =
        http.postForEntity("/api/work-orders", Map.of("orderNo", "JUNIT-MISSING"), Map.class);
    assertEquals(400, response.getStatusCode().value());
    assertEquals("VALIDATION_ERROR", response.getBody().get("code"));
    assertNotNull(response.getBody().get("traceId"));
  }

  @Test
  void failureAfterTaskParameterAndAssociationWritesRollsBackEverything() {
    String tag = "JUNIT-" + UUID.randomUUID().toString().substring(0, 8);
    LocalDateTime due = LocalDateTime.of(2026, 12, 5, 17, 0);
    var order =
        orders.create(
            new WorkOrderRequest(tag, "模拟JUnit箱包", 10, 3, due, true, WorkOrderStatus.RELEASED));
    var operation =
        operations.create(
            new OperationRequest(
                order.getId(), "CUT", "裁剪", 1, new BigDecimal("12.500"), null, "CUT"));
    String key = "rollback-" + UUID.randomUUID();
    var request =
        new SchedulingTaskRequest(
            List.of(order.getId()),
            null,
            null,
            null,
            null,
            due.minusDays(1),
            due,
            "HYBRID_EDD_SPT",
            new StrategyParams(true, 0, 10, true, true),
            null);
    long before = jdbc.queryForObject("SELECT COUNT(*) FROM scheduling_strategy_param", Long.class);
    // Only the final mapper call is fault-injected. All preceding writes use real MySQL.
    failReserve.set(true);
    try {
      assertThrows(IllegalStateException.class, () -> tasks.submit(key, request));
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM scheduling_task WHERE request_key=?", Integer.class, key));
      assertEquals(
          before,
          jdbc.queryForObject("SELECT COUNT(*) FROM scheduling_strategy_param", Long.class));
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM task_work_order WHERE work_order_id=?",
              Integer.class,
              order.getId()));
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM work_order_reservation WHERE work_order_id=?",
              Integer.class,
              order.getId()));
    } finally {
      failReserve.set(false);
      operations.delete(operation.getId());
      orders.delete(order.getId());
    }
  }
}
