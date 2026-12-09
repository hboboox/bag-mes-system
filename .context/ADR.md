# ADR — 架构决策记录

> 格式：背景 → 决策 → 备选 → 后果。新决策追加在末尾，已废弃的标注「已被 ADR-x 取代」。

---

## ADR-001 开源参考与选型调研（2026-12-08）

**背景**：任务书要求先参考开源 MES 项目结构，再基于老师提供的 `mes/` 工程开发，严禁照搬。

**调研结论**

| 参考对象 | 可借鉴点 | 不采用的部分 |
|---|---|---|
| LiteMES（Gitee，Spring Boot + MyBatis + Vue/Element UI） | 主数据 → 工单 → 报工 的模块划分；物料/BOM 独立菜单 | Shiro 权限、Vue 2 + Element UI 已过时 |
| 基于 vue-element-plus-admin 的云 MES（Spring Boot + MyBatis-Plus + Redis） | 前端“路由即菜单”、Axios 统一拦截、后端 controller/service/mapper 分层 | 多租户、代码生成器，对课程项目属过度设计 |
| SimpleMES（GitHub） | BOM 多级展开、工序挂接点的领域概念 | 技术栈（Groovy 生态）与本项目不同 |

**决策**：沿用老师工程的 Java 21 + Spring Boot 4.0.0 + `com.example.mes` 包结构；只借鉴分层与模块划分思路，代码全部按本项目需求自行编写。

---

## ADR-002 持久层选 MyBatis-Plus（Boot 4 专用 starter）

**背景**：需要与 Spring Boot 4.0 兼容的 ORM。

**决策**：`com.baomidou:mybatis-plus-spring-boot4-starter:3.5.19` + `mybatis-plus-jsqlparser`（分页插件 3.5.9 起拆分为独立模块），通过 `mybatis-plus-bom` 统一版本。

**备选**：
- Spring Data JPA：Boot 原生支持，但 BOM 展开、报表类 SQL 更适合 MyBatis 手写；国内课程资料也以 MyBatis-Plus 为主。
- 旧 `mybatis-plus-spring-boot3-starter`：自动配置类与 Boot 4 不兼容，启动报 `factoryBeanObjectType` 错误，排除。

**后果**：MyBatis-Plus 3.5.19 的 BOM 基于 Boot 4.1.0 编译，本项目父 POM 仍为 4.0.0；已通过 23 个集成测试验证启动与 CRUD、分页正常。升级 Boot 时同步复核。

---

## ADR-003 Excel 解析选 Apache POI 而非 EasyExcel

**背景**：任务书建议 EasyExcel / Apache POI。

**决策**：Apache POI `poi-ooxml 5.5.1`。

**理由**：EasyExcel 已于 2025-09 归档停止维护，后继 FastExcel / Apache Fesod 仍在孵化期且未声明 Boot 4 兼容；POI 是纯 Java 库，与 Spring 版本无耦合；模板数据量小（百行级），无需 EasyExcel 的流式读取优势。未选 POI 6.0.0 是因为刚发布，生态（文档、问答）尚不充分。

---

## ADR-004 统一响应与 HTTP 状态码约定

**背景**：老师提供的 `Result<T>{code,status,message,data}` 冻结不可改；原 `WorkOrderController` 在“工单不存在”时返回 HTTP 200 + `code=404`。

**决策**：
- 业务异常（`BusinessException`）：HTTP 200，业务码写入 `Result.code`，与原工程风格一致。
- 框架级错误：参数校验 400、路由不存在 404、方法不支持 405、上传超限 413、未知异常 500，body 依然是 `Result`。
- 前端 Axios 拦截器以 `status` 字段为准，同时兼容非 2xx 响应。

**后果**：前端只需判断一个字段；监控/网关仍能依据 HTTP 状态码发现系统级错误。

---

## ADR-005 模板「装配工序」列数据不符合字段定义的处理

**背景**：「MES导入字段对照」规定 `operation` 取值为 裁料 / 车缝 / 总装 / 包装；但「BOM清单」该列实际内容是“侧袋”“主袋”“1箱装20个”“BOM根节点，1个成品”等部位/说明文字，「备注」列全部为空——疑似录入时整体错列。

**决策**：导入时值属于工序枚举则写 `operation`，否则并入 `remark`，`operation` 置 NULL。Python 生成脚本与后端导入服务使用同一规则。

**备选**：原样写入 operation（会污染工序字段，后续工序级领料/报工无法挂接）；按层级臆造工序（无依据，属于编造数据）。

**待办**：向老师确认模板意图；若补充了真实工序，重新运行导入即可按业务键更新。

---

## ADR-006 测试数据库使用 H2（MySQL 模式）+ CI 真实 MySQL 校验脚本（脚本名已随 ADR-011 更新为 01~04）

**决策**：单元/集成测试使用 H2 内存库（`MODE=MySQL`），CI 无需外部服务即可跑通；另设 `db-scripts` Job 用 MySQL 8.4 容器执行 `schema.sql`/`data.sql` 并校验 67/41 条与含损耗用量公式，弥补 H2 方言差异风险。

---

## ADR-007 实验三 mes-scheduling 并入 backend/，包迁移到 com.example.mes.scheduling（2026-12-08）

**背景**：实验三是 Boot 3.5 / Java 17 / `com.mes.scheduling` 的独立工程，本仓库是 Boot 4.0 / Java 21 / `com.example.mes`。要求 100% 继承实验一~三成果，且不能出现包冲突。

**决策**：源码整体平移到 `com.example.mes.scheduling.*`（只改 package/import，类名与逻辑不动），删除其启动类，由 `MesApplication` 统一扫描；XML Mapper 放 `resources/mapper/scheduling/`，命名空间同步改名；`logback-spring.xml` 原样保留。

**备选**：保留 `com.mes.scheduling` 并加 `scanBasePackages`（两个根包，后续新模块归属混乱）；做成 Maven 多模块（版本不同，需要重复维护依赖，课程项目过度设计）。

**后果**：实验三的类在新包下可直接被新模块（派工、报工）调用；原工程归档在 `docs/assets/experiment-03/` 供对照。

---

## ADR-008 两套接口契约暂时并存（待决部分已由 ADR-012 拍板）

**背景**：新模块约定 `/api/v1/` + `Result<T>{code,status,message,data}`（冻结）；实验三是 `/api/...` + `ApiResponse{code,message,data,traceId,timestamp}`，并使用真实 HTTP 状态码（201/400/404/409/500），其集成测试与截图证据都基于这套契约。

**决策**：本次合并不改实验三的路径与响应体，保证“原样继承”和实验三测试可复跑。实验三的 `GlobalExceptionHandler` 限定 `basePackages = "com.example.mes.scheduling"` 且 `@Order(HIGHEST_PRECEDENCE)`，只处理排产模块；原有全局处理器不限包，兜底其余接口。

**后果**：前端需按模块区分两种响应结构；`/api/v1/work-orders`（原工程模拟工单）与 `/api/work-orders`（实验三真实工单）同时存在。**是否统一为 `/api/v1` + `Result<T>` 需用户决定**，统一时应同步修改实验三集成测试与接口文档。

---

## ADR-009 Spring Boot 3.5 → 4.0 的兼容性改动

| 实验三原写法 | 改为 | 原因 |
|---|---|---|
| `com.fasterxml.jackson.databind.ObjectMapper`、`JsonProcessingException` | `tools.jackson.databind.ObjectMapper`、`tools.jackson.core.JacksonException` | Boot 4 默认 Jackson 3 |
| `spring.jackson.mapper.allow-coercion-of-scalars=false` | `config/JacksonConfig`（`JsonMapperBuilderCustomizer` + CoercionConfig） | Jackson 3 删除了该 MapperFeature |
| `mybatis-spring-boot-starter 3.0.5` | 复用 `mybatis-plus-spring-boot4-starter`，`mybatis-plus.mapper-locations=classpath*:/mapper/**/*.xml` | 两个 starter 同时存在会重复注册 SqlSessionFactory |
| `org.springframework.boot.test.web.client.TestRestTemplate` | `org.springframework.boot.resttestclient.TestRestTemplate` + `@AutoConfigureTestRestTemplate` | Boot 4 拆分到 `spring-boot-resttestclient` |

---

## ADR-010 同名 Bean 使用全限定名 Bean 命名

**背景**：`WorkOrderController`、`GlobalExceptionHandler` 在新旧两个包中同名，默认 Bean 名冲突导致启动失败。

**决策**：`@SpringBootApplication(nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)`。不重命名实验三的类，保持继承原貌。Mapper 由 `@MapperScan` 注册，仍用短名（如 `schedulingTaskMapper`），实验三测试中的 `@Qualifier` 不受影响。

---

## ADR-011 数据库脚本重组为 01~04，并新增闭环四表（2026-12-08）

**决策**：

| 脚本 | 内容 |
|---|---|
| 01_schema_scheduling.sql | 实验三 15 张表（含 `scheduling_task` 的 COMPLETED） |
| 02_schema_material_bom.sql | `mes_material`、`mes_bom`、系统审计表 `mes_operation_log` |
| 03_schema_closed_loop.sql | `work_dispatch`、`production_report`、`salary_rule`、`salary_settlement` |
| 04_data_seed.sql | 实验二/三排产种子数据 + 67 物料 / 41 BOM（生成段） |

共 22 张表（15 + 2 + 4 + 审计 1）。全部 `CREATE TABLE IF NOT EXISTS`、种子数据按业务键 `NOT EXISTS` 去重，可重复执行，CI 在 MySQL 8.4 上连续执行两遍验证。

**闭环表的一致性约束放在数据库层**：派工单的 (工序, 工单) 复合外键引用 `operation(id, work_order_id)`；报工单的 (派工单, 工单, 工序, 人员) 复合外键引用派工单，保证报工内容与派工一致；结算的 (报工单, 人员) 复合外键保证结算给报工人；`salary_rule` 用 `active_rule_code` 唯一列保证同一规则编码只有一个启用版本（沿用实验三 `active_fingerprint` 的做法）。

**为兼容 H2 测试库对实验三原文件做的最小改动**（MySQL 上语义等价）：去掉 `SET NAMES`（01）；BOOLEAN 列 CHECK 的 0/1 写成 FALSE/TRUE（01 三处）；`START TRANSACTION` 写成 `BEGIN`（04）。

**取代**：此前未提交的 v2 闭环草案（process_step / employee 等独立表）与实验三表重复，已废弃删除；原 `schema.sql`、`data.sql` 由 02、04 取代。

**已知缺口**：`salary_rule.operation_code` 无外键（`operation.operation_code` 按工单重复，无工序字典表）；`work_order` 无产品编码，暂不能关联 BOM。

---

## ADR-012 架构拍板：业务闭环沿用 ApiResponse；工单关联产品编码；排产结果可发布（2026-12-08）

**决策（架构总控拍板）**：
1. 实验三 `/api/...` + `ApiResponse` 原样保留；**派工、报工、薪资规则、薪资结算等新业务接口统一用 `/api/...` + `ApiResponse<T>`**。物料/BOM/导入/监控继续用 `/api/v1` + `Result<T>`。删除占位类 `controller.WorkOrderController`（`/api/v1/work-orders/{workOrderNo}`）及 `WorkOrderDetailDTO`。本条取代 ADR-008 的待决部分。
2. 新业务代码放在 `com.example.mes.closedloop.*`，复用 `scheduling.common.ApiResponse` 与 `scheduling.exception.BusinessException`；实验三的 `GlobalExceptionHandler` 作用范围扩展为 `{scheduling, closedloop}` 两个包，`@MapperScan` 增加 `closedloop.mapper`。
3. `work_order` 增加可空列 `product_code`（关联 `mes_bom.parent_code`），演示工单 DEMO-BAG-001 填 `F-001`。`WorkOrderRequest` 增加可选末尾字段 `productCode`，并保留原 7 参数构造，实验二/三请求体与测试不受影响。
4. `scheduling_result.ck_result_status` 增加 `PUBLISHED`。**同时修改实验三 `ExecutionMapper.booked`**：占用时段的判断从 `scheduling_status='FEASIBLE'` 改为 `IN ('FEASIBLE','PUBLISHED')`。否则发布后的方案不再占用设备和人员，后续排产会重复占用同一资源。
5. 发布幂等：结果行 `FOR UPDATE` 加锁，再用条件更新 `FEASIBLE→PUBLISHED`，第二次发布返回 409 `ALREADY_PUBLISHED`；`work_dispatch.scheduling_result_detail_id` 由普通索引改为唯一索引 `uk_dispatch_detail`，数据库层保证一条明细最多一张派工单。代价是派工单取消后不能针对同一明细重新派工，需要重新排产。

**已有数据库升级**：`db/migration/V20261208__work_order_product_code_result_published.sql`（只执行一次；新库直接跑 01~04）。

---

## ADR-013 新建工单带标准工艺路线；物料库存台账独立建表（2026-12-09）

**背景**：导师反馈需要现场演示「新建工单 → 齐套缺料 → 采购入库 → 重新齐套 → 排产」的物资闭环，并显式展示 6 道串行工序。

**决策**：
1. 新增 `POST /api/work-orders/with-routing`（closedloop 包，`ApiResponse`）：入参 orderNo / productName（可空，默认取成品物料名）/ productCode / quantity / priority / dueDate；工单固定 `RELEASED`、`material_ready=false`，同一事务内按 裁剪→缝纫→粘合→装配→质检→包装 写入 6 道工序，`predecessor_operation_id` 指向上一道。整批工时 = 单件标准工时 × 数量，单件工时与 DEMO 种子一致（0.75/1.5/0.5/0.625/0.375/0.25 分）。产品编码必须存在且已维护 BOM。**实验三原 `POST /api/work-orders` 不改**：它要求显式 materialReady/status 且不建工序，改它会破坏实验三契约与既有测试。
2. 新增 `GET /api/work-orders/{id}/routing`：工序 + 单件/整批工时 + 前驱名称 + 当前状态（派工单最新状态；无派工但在 FEASIBLE/PUBLISHED 结果中为 SCHEDULED；否则 NOT_SCHEDULED）。
3. 库存：新表 `mes_material_stock`（02 脚本，第 23 张表），而不是给 `mes_material` 加列，保持 `mes_material` 与模板字段对照一致。`PATCH /api/v1/materials/{code}/stock`（`Result<T>`，mode=IN 累加 / SET 覆盖）、`GET /api/v1/materials/stocks?codes=`。
4. 齐套校验 `availableStocks` 改为可选：省略时读库存台账；传数组时行为与原约定完全一致（实验/测试兼容）。校验只读库存、不预留不扣减，领料出库不在本期范围。

**升级**：`db/migration/V20261209__material_stock.sql`（可重复执行）。

## ADR-014 库存变动联动失效齐套标记；排产准入按实时库存复核（2026-12-09）

**背景**：独立 QA 发现两项阻断：① `WebConfig` 未放行 PATCH，浏览器经 Vite 代理（保留 Origin）调用库存/派工 PATCH 得到 403；② `work_order.material_ready` 是齐套时刻的快照，库存盘点调低/归零后不会失效，已齐套未排产工单仍可排产。

**决策**：
1. CORS allowedMethods 加 PATCH；默认白名单 `http://localhost:5173,http://127.0.0.1:5173`。
2. 库存 PATCH 成功后同一事务内 `FOR UPDATE` 锁定 RELEASED + material_ready=true + product_code 非空 + 不在 FEASIBLE/PUBLISHED 结果中的工单，按台账重算，缺料降级为 false；降级工单号放入响应 `downgradedOrders`。只降级不升级（升级须人工重新齐套）。
3. 实验三 `scheduling` 包新增扩展点接口 `MaterialAvailabilityGuard`，`SchedulingTaskServiceImpl.submit` 与 `SchedulingExecutionService.load` 通过 `ObjectProvider` 可选调用；`closedloop.MaterialAvailabilityService` 实现，缺料抛 409。无 product_code 的实验三工单不受影响，接口契约不变。
4. 准入复核只拒绝不回写（回写会随 409 回滚；REQUIRES_NEW 在测试事务内有锁等待风险）。

**代价**：齐套仍不预留库存，多张工单可同时按同一批库存判为齐套。

## ADR-015 多产品种子与期初库存；建单自动齐套（2026-12-09）

**背景**：用户反馈新建工单下拉只有 F-001、且新工单总是缺料，无法演示异款换线与直接排产。

**决策**：
1. `04_data_seed.sql` 第四段（GENERATED 段之外，重新从 Excel 生成不会覆盖）新增 F-002 商务防水拉杆箱24寸（G-005~G-008）、F-003 轻便休闲斜挎包（G-009~G-010），外购料复用 M01~M11，仅新增 M06-009 铝合金拉杆、M06-010 静音万向轮。物料 67→77，BOM 41→92。
2. 第五段为 64 种外购料写期初库存：默认 5000；单件用量大的按“三款成品最大单件需求 × 500 件”向上取整到千位（M08-001 215000、M08-002 33000）。用户示例是“一律 5000”，但车缝线按米计，5000 只够 11 件 F-001，不改无法解决“总是缺料”。
3. `POST /api/work-orders/with-routing` 建单后调用 `WorkOrderMaterialsService.check(id, null)`（按台账），响应新增 `kitting` 字段（GET routing 时为 null）。
4. 测试库同样带期初库存，不再需要测试专用库存种子；需要空台账的用例自行 `DELETE FROM mes_material_stock`（事务回滚）。

## ADR-016 演示班次覆盖整个 2026-12（2026-12-09）

**背景**：种子班次只有 12-01~12-05 白班，按当天日期 12-09~12-14 排产新建工单全部 `NO_QUALIFIED_RESOURCE_WINDOW`。

**决策**：04 种子新增 12-06~12-31 白班 `DEMO-SHIFT-6~31`（08:00~17:00）与夜班 `DEMO-SHIFT-N6~N31`（20:00~次日 05:00），共 57 个班次，沿用 `DEMO-SHIFT-` 前缀由原 CROSS JOIN 分配给全部演示设备与操作工。12-01~12-05 不加夜班，保留实验三证据和排产时刻断言。工序编码核对为 CUT/SEW/GLUE/ASSEMBLE/QC/PACK，与能力/技能表一致，不改为 OP- 前缀。`SchedulingConstraintApiTest` 的班外窗口改到 2027-01。

**代价**：12 月初与中下旬产能口径不同；同一批操作工既排白班又排夜班，仅为演示简化。
