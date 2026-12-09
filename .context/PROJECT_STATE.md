# PROJECT_STATE — 项目全局状态

> 冷启动先读本文件与 `REPO_MAP.md`。每完成一个 WBS 工作包更新一次。

## 1. 项目概况

| 项 | 内容 |
|---|---|
| 项目 | 箱包企业制造执行系统（MES），课程期末项目 |
| 远程仓库 | https://github.com/hboboox/bag-mes-system |
| 后端 | Java 21 · Spring Boot 4.0.0 · MyBatis-Plus 3.5.19 · MySQL 8 · Apache POI 5.5.1 |
| 前端 | Vue 3 · Vite · Element Plus · Axios · Vue Router · ECharts 6 |
| 包结构 | `com.example.mes`（controller / service / mapper / entity / dto / vo / common / config / aspect）；实验三排产底座在 `com.example.mes.scheduling.*` |
| 接口规范 | 排产（实验三）与业务闭环（派工/报工/薪资）：`/api/...` + `ApiResponse{code, message, data, traceId, timestamp}`（ADR-012，新增接口一律用这套）；物料/BOM/导入/监控：`/api/v1/` + `Result<T>{code, status, message, data}`（**结构冻结**） |
| CI | GitHub Actions：后端 `mvnw verify`（H2）+ MySQL 8.4 执行 01~04 两遍并校验 23 表/数据量 + 实验三 `MySqlIntegrationTest` + 前端 `vite build` |

## 2. 当前进度（Current Progress）

**阶段 0：工程基建（已完成）**

- [x] `mes/` 工程规范化为 `backend/`，补齐依赖与分层
- [x] 全局异常处理 `GlobalExceptionHandler`、AOP 耗时监控 + 操作日志审计 `ApiLogAspect`
- [x] 解析 Excel 模板 → 物料/BOM 初始化数据（67 物料 / 41 BOM，现位于 `db/04_data_seed.sql` 生成段）
- [x] 物料主数据 CRUD、BOM 多级展开、物料需求计算、Excel 导入接口
- [x] 前端骨架：五大菜单、物料/BOM/导入/操作日志页面
- [x] 交付文档模板（docs/01~04）、CI 流水线

**阶段 0.5：实验一~三底座合并（已完成，2026-12-08）**

- [x] `JavaEE-Experiment-03/mes-scheduling` 并入 `backend/`，包迁移到 `com.example.mes.scheduling.*`（ADR-007）
- [x] Boot 3.5 → 4.0 适配：Jackson 3、TestRestTemplate 新包、MyBatis-Plus starter 承载实验三 XML Mapper（ADR-009）
- [x] 同名 Bean（WorkOrderController、GlobalExceptionHandler）用全限定名 Bean 命名解决；实验三异常处理按包隔离（ADR-010）
- [x] 数据库脚本重组为 `db/01~04`：15 张排产表 + 物料/BOM 2 张 + 闭环 4 张（派工/报工/薪资规则/薪资结算）+ 审计 1 张 = 22 张
- [x] 实验一 PNG、实验三架构图/证据/截图、实验二接口文档归档到 `docs/assets/`、`docs/接口文档.md`
- [x] 测试：H2 32 个通过；`MySqlIntegrationTest`（2 个）在 CI 的真实 MySQL 上执行

**阶段 1：规范对齐 + 排产发布与派工（成员 A，已完成，2026-12-08）**

- [x] 删除占位接口 `/api/v1/work-orders/{workOrderNo}`；`work_order.product_code` 关联 BOM；结果状态增加 PUBLISHED（ADR-012）
- [x] `POST /api/scheduling-tasks/{taskId}/publish`、`GET /api/dispatches`、`GET /api/dispatches/{id}`、`PATCH /api/dispatches/{id}/status`
- [x] 测试：H2 `DispatchApiTest` 7 个；真实 MySQL `MySqlDispatchIntegrationTest`（执行排产 → 发布 → 流转）在 CI 执行

**阶段 2：物料齐套、车间报工与薪资核算后端（成员 B/C/D）**

- [x] 工单 BOM 展开并汇总净需求和含损耗需求，按调用方库存快照更新 `material_ready`。
- [x] 报工提交、查询和审核，按派工数量互斥校验，审核通过达标时自动完工并允许后道工序报工。
- [x] 薪资规则版本启停、按月核算与防重、明细及按人汇总。
- [x] JUnit 集成用例覆盖接口契约、业务约束和并发提交/核算。

**前端状态（成员 A）**
- [x] 前端 5 个演示页面（成员 A）：工单与资源看板、智能排产工作台、派工与报工台、薪资规则与核算中心、接口耗时与审计日志；`request.js` 兼容两种响应。报工/薪资页按 `docs/接口约定-报工与薪资.md` 调用
- [x] 本机 Node 22 + H2 后端逐页点验：看板齐套校验（缺料/齐套回写）、排产工作台、派工报工（含次品）、班组长审核、薪资规则启用与月度核算（防重算）、审计日志
- [x] QA 合入（2026-12-08）：Codex 分支 9221563 红线审查通过（未改 scheduling 包与 db/01~04）；前端改用 `includeTotals` 汇总、接入齐套校验、删除“接口尚未上线”占位
- [x] 端到端全链路 `FullClosedLoopE2ETest`（H2）+ `MySqlFullClosedLoopE2ETest`（CI 真实 MySQL）：工单 F-001 → 物料需求 → 齐套 → HYBRID_EDD_SPT 排产 → 发布 → 报工（合格+次品）→ 审核自动完工 → 薪资规则 → 核算扣款与防重算

**阶段 3：导师反馈改进（2026-12-09）**
- [x] 新建工单自动生成 6 道串行工序（`POST /api/work-orders/with-routing`），看板「新建工单」弹窗与「工艺路线」步骤条（ADR-013）
- [x] 物料库存台账 `mes_material_stock`（第 23 张表）+ 物料页「入库/调整」；齐套校验默认读台账
- [x] 引入 ECharts 6（Apache-2.0）：设备甘特图（全部设备纵轴、工单配色、Tooltip 含分配理由、交期红色虚线）、看板设备负载柱状图与工单齐套/状态环形图
- [x] 测试 76 个（原 72 + 新增 4），H2 全过；本机 bag_mes 已执行 V20261209 迁移

**阶段 4：独立 QA 阻断修复与多产品（2026-12-09）**
- [x] CORS 放行 PATCH（库存调整、派工人工完工在浏览器里原先 403）（ADR-014）
- [x] 库存 PATCH 联动重检已齐套未排产工单并降级；排产提交/执行经 `MaterialAvailabilityGuard` 按实时库存复核（ADR-014）
- [x] 种子新增 F-002/F-003（物料 77、BOM 92）与 64 行期初库存；建单自动齐套，响应带 `kitting`（ADR-015）
- [x] 排产工作台工单表「工艺路线摘要」列 + 行展开 6 道工序明细
- [x] 测试 81 个（H2 77 + CI MySQL 4）；本机 bag_mes 已重跑 01~04（物料 77 / BOM 92 / 期初库存 64）
- [x] 班次扩到整个 12 月（57 个，ADR-016）；测试 82 个（H2 78 + CI MySQL 4）

### 接口契约变更（Contract Changes）

- 新增接口沿用 `/api/...` 与 `ApiResponse<T>`。审核和规则启用兼容 `POST`、`PATCH`，薪资明细查询默认返回数组。
- 薪资查询支持 `includeTotals=true` 返回明细和按人汇总。齐套核对使用调用方的 `availableStocks`，不占用或扣减库存。
- 请求字段与返回格式见 [接口约定-报工与薪资](../docs/接口约定-报工与薪资.md)。
- 业务边界：次品占用报工额度；派工单报满但合格数未达派工数量时保持 `IN_PROGRESS`，由班组长人工完工（docs/04 第 5 条）。

## 3. 关键约束

1. `Result<T>` 的 4 个字段与静态工厂方法签名不得改动（老师提供的接口契约）。
5. 实验三代码与 `db/01` 原样继承，只允许做兼容性改动并在文件头/ADR 写明（目前：包名、Jackson 3、TestRestTemplate、BOOLEAN CHECK 写法）。
2. `mes_material` / `mes_bom` 字段名严格对齐模板「MES导入字段对照」Sheet。
3. 数量计算一律 `BigDecimal` + `HALF_UP`，含损耗用量保留 3 位小数。
4. 数据库密码只走环境变量 `MES_DB_PASSWORD`，禁止提交到仓库。

## 4. 本地运行

```bash
# 1) 建库并导入初始化数据
mysql -uroot -p -e "CREATE DATABASE bag_mes DEFAULT CHARACTER SET utf8mb4"
for f in 01_schema_scheduling 02_schema_material_bom 03_schema_closed_loop 04_data_seed; do
  mysql -uroot -p --default-character-set=utf8mb4 bag_mes < backend/src/main/resources/db/$f.sql
done   # 四个脚本都可重复执行（IF NOT EXISTS + NOT EXISTS 去重）
# 2) 后端
cd backend && MES_DB_PASSWORD=你的密码 ./mvnw spring-boot:run
# 3) 前端
cd frontend && npm install && npm run dev   # http://localhost:5173
```

## 5. 已知问题 / 风险

| # | 问题 | 处理 |
|---|---|---|
| 1 | 模板「BOM清单」的「装配工序」列填的是部位说明（侧袋、主袋…），不是工序枚举 | 落库到 remark，operation 置空，见 ADR-005；需老师确认 |
| 2 | 模板 BOM 只有 F-001 一个成品，排产演示数据不足 | 阶段 1 补充 2~3 个款号 BOM |
| 3 | Redis 依赖保留但未使用 | 阶段 3 用于排产结果缓存，或移除 |
| 4 | 两套接口契约并存（`/api/v1`+`Result<T>` 与 `/api/`+`ApiResponse`） | 已拍板（ADR-012）：业务模块用 `ApiResponse`，前端 Axios 同时兼容两种 |
| 5 | `salary_rule.operation_code` 无法加外键：`operation` 表按工单逐行存工序，`operation_code` 不唯一，也没有工序字典表 | 先用 CHECK 外的 Service 校验；如需强约束，新增工序字典表 |
| 6 | `work_order.product_code` 无外键（mes_material 在 02 才建表） | 已加可空列和索引；写入时由 Service 校验存在性（待做） |
| 7 | `docs/assets/experiment-03/evidence/` 日志里含本机 Windows 路径（用户名） | 已公开；如介意可脱敏后重新提交 |
