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

## ADR-006 测试数据库使用 H2（MySQL 模式）+ CI 真实 MySQL 校验脚本

**决策**：单元/集成测试使用 H2 内存库（`MODE=MySQL`），CI 无需外部服务即可跑通；另设 `db-scripts` Job 用 MySQL 8.4 容器执行 `schema.sql`/`data.sql` 并校验 67/41 条与含损耗用量公式，弥补 H2 方言差异风险。
