package com.example.mes.closedloop;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.ActiveProfiles;

/**
 * 同一条端到端闭环在真实 MySQL 8 上再跑一遍（锁语句、CHECK 约束、DECIMAL 舍入与 H2 存在差异）。
 * 不启用 test profile，数据源取 MES_DB_URL 等环境变量；仍在测试事务内执行并回滚。
 * CI 的 db-scripts Job 以 MES_TEST_MYSQL=true 运行 MySql*IntegrationTest / MySql*E2ETest。
 */
@ActiveProfiles(inheritProfiles = false)
@EnabledIfEnvironmentVariable(named = "MES_TEST_MYSQL", matches = "true")
class MySqlFullClosedLoopE2ETest extends FullClosedLoopE2ETest {}
