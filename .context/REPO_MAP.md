# REPO_MAP — 仓库文件地图

```
bag-mes-system/
├── .context/                    # 项目上下文（冷启动必读）
│   ├── PROJECT_STATE.md         # 全局状态、约束、运行方式
│   ├── REPO_MAP.md              # 本文件
│   ├── ADR.md                   # 架构决策记录
│   └── WBS.md                   # 任务拆解表
├── .github/workflows/ci.yml     # CI：后端测试 + MySQL 01~04 校验 + 实验三集成测试 + 前端构建
├── backend/                     # Spring Boot 4 后端（由老师提供的 mes/ 升级而来）
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/example/mes/
│       │   ├── MesApplication.java
│       │   ├── aspect/          # ApiLogAspect：接口耗时 + 操作日志审计
│       │   ├── common/          # ErrorCode、BusinessException、GlobalExceptionHandler、QtyCalculator
│       │   ├── config/          # MybatisPlusConfig（分页、Mapper 扫描）、WebConfig（CORS）
│       │   ├── controller/      # WorkOrder / Material / Bom / Import / Monitor
│       │   ├── dto/             # 请求对象（含校验注解）
│       │   ├── entity/          # Material、Bom、OperationLog
│       │   ├── mapper/          # MyBatis-Plus BaseMapper
│       │   ├── service/         # MaterialService、BomService、ExcelImportService、OperationLogService
│       │   ├── vo/              # Result<T>（冻结）、PageVO、BomNodeVO、MaterialRequirementVO、ImportResultVO
│       │   ├── scheduling/      # 实验三排产底座：controller/service/mapper/dto/enums/exception/web（ApiResponse、AccessLogFilter）
│       │   └── closedloop/      # 业务闭环：齐套、派工、报工、薪资（均已完成），复用 scheduling 的 ApiResponse/BusinessException
│       ├── main/resources/
│       │   ├── application.properties
│       │   ├── logback-spring.xml   # 实验三日志配置（traceId）
│       │   ├── mapper/scheduling/*.xml  # 实验三 XML Mapper
│       │   └── db/01_schema_scheduling.sql, 02_schema_material_bom.sql, 03_schema_closed_loop.sql, 04_data_seed.sql, migration/（旧库升级脚本，不自动执行）
│       └── test/                # H2 集成测试 + 单元测试；closedloop/FullClosedLoopE2ETest 为端到端全链路；MySql*Test 仅 MES_TEST_MYSQL=true 时执行（CI db-scripts）
├── frontend/                    # Vue 3 + Vite + Element Plus
│   └── src/
│       ├── api/                 # request.js（两种响应拦截）、masterData.js、scheduling.js、closedLoop.js、monitor.js
│       ├── components/          # EChart.vue（ECharts 按需封装）、GanttChart.vue（设备甘特图）
│       ├── layout/AppLayout.vue # 侧边栏 + 顶栏
│       ├── router/              # index.js（路由）、menu.js（五大菜单）
│       └── views/               # Dashboard、master-data/*、monitor/*、Placeholder
├── docs/                        # 四份交付文档 + 接口文档.md（实验二）
│   └── assets/experiment-01/, experiment-03/  # 实验一截图；实验三架构图、证据、截图、原始 SQL
├── scripts/gen_sql_from_excel.py# Excel → 04_data_seed.sql 物料/BOM 生成段（F-001）；F-002/F-003 与期初库存在第四、五段手工维护
└── 箱包BOM与物料主数据模板.xlsx   # 业务数据模板（数据源）
```

## 接口清单

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/v1/materials | 物料分页：keyword、materialGroup、procurementType、page、size |
| GET/PUT/DELETE | /api/v1/materials/{code} | 物料详情 / 修改 / 删除（被 BOM 引用时拒绝删除） |
| POST | /api/v1/materials | 新增物料 |
| GET | /api/v1/boms?parentCode= | 单层 BOM |
| GET | /api/v1/boms/{code}/tree | 多级展开 |
| GET | /api/v1/boms/{code}/requirements?quantity= | 物料需求（含各级损耗） |
| GET | /api/v1/materials/stocks?codes= | 物料当前库存（库存台账 mes_material_stock） |
| PATCH | /api/v1/materials/{code}/stock | 入库（mode=IN 累加）/ 盘点调整（mode=SET 覆盖） |
| POST | /api/v1/imports/bom-material | 上传 Excel 模板导入 |
| GET | /api/v1/monitor/operation-logs | 操作日志分页 |

实验三排产模块（`/api/...` + `ApiResponse`，详见 `docs/接口文档.md` 与 `docs/assets/experiment-03/README-实验三.md`）：

| 方法 | 路径 | 说明 |
|---|---|---|
| POST/GET | /api/work-orders | 新增 / 分页查询工单 |
| GET/PUT/DELETE | /api/work-orders/{id} | 工单详情 / 修改 / 删除 |
| POST/GET | /api/operations | 新增 / 查询工序 |
| GET/PUT/DELETE | /api/operations/{id} | 工序详情 / 修改 / 删除 |
| POST/GET | /api/equipment | 新增 / 查询设备 |
| GET/PUT/DELETE | /api/equipment/{id} | 设备详情 / 修改 / 删除 |
| POST/GET | /api/scheduling-tasks | 创建 / 查询排产任务 |
| GET | /api/scheduling-tasks/{id}、/{id}/inputs | 任务详情 / 输入快照 |
| PATCH | /api/scheduling-tasks/{id}/status | 修改任务状态 |
| POST | /api/scheduling-tasks/{id}/cancel | 取消任务 |
| POST | /api/scheduling-tasks/{id}/execute、/compare | 执行排产 / 策略对比 |
| GET | /api/scheduling-tasks/{id}/results | 排产结果 |

业务闭环模块（`com.example.mes.closedloop`，同样使用 `/api/...` + `ApiResponse`，ADR-012）：

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/scheduling-tasks/{taskId}/publish | 发布 FEASIBLE 排产结果并生成派工单 |
| GET | /api/dispatches | 派工单列表：status、workerId、workOrderId、taskId |
| GET | /api/dispatches/{id} | 派工单详情 |
| PATCH | /api/dispatches/{id}/status | 派工状态流转 |
| GET | /api/resources | 资源看板：设备+工序能力、操作工+技能、班次（只读） |
| GET | /api/work-orders/{id}/bom-requirements | 工单物料需求（净用量、含损耗、来源） |
| POST | /api/work-orders/{id}/kitting-check | 齐套校验，回写 material_ready；不传 availableStocks 时读库存台账 |
| POST | /api/work-orders/with-routing | 新建工单（RELEASED、缺料）并自动生成 6 道串行工序 |
| GET | /api/work-orders/{id}/routing | 工艺路线：工序、单件/整批工时、前驱、当前状态 |
| POST/GET | /api/production-reports、/{id}、/{id}/audit | 报工提交、查询、班组长审核 |
| GET/POST | /api/salary-rules、/{id}/enable、/{id}/disable | 薪资规则版本管理 |
| POST/GET | /api/salary-settlements/calculate、/api/salary-settlements?includeTotals=true | 月度核算、明细与按人汇总 |

字段细节见 `docs/接口约定-报工与薪资.md`。

## 自动化资产

| 名称 | 位置 | 用途 |
|---|---|---|
| gen_sql_from_excel | scripts/gen_sql_from_excel.py | Excel 模板 → 04_data_seed.sql 标记段，模板变更后重跑 |
| CI | .github/workflows/ci.yml | push 自动编译测试 |
