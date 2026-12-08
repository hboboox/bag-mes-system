# REPO_MAP — 仓库文件地图

```
bag-mes-system/
├── .context/                    # 项目上下文（冷启动必读）
│   ├── PROJECT_STATE.md         # 全局状态、约束、运行方式
│   ├── REPO_MAP.md              # 本文件
│   ├── ADR.md                   # 架构决策记录
│   └── WBS.md                   # 任务拆解表
├── .github/workflows/ci.yml     # CI：后端测试 + MySQL 脚本校验 + 前端构建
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
│       │   └── vo/              # Result<T>（冻结）、PageVO、BomNodeVO、MaterialRequirementVO、ImportResultVO
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/schema.sql, data.sql
│       └── test/                # H2 集成测试 + 单元测试
├── frontend/                    # Vue 3 + Vite + Element Plus
│   └── src/
│       ├── api/                 # request.js（Result<T> 拦截器）、masterData.js、monitor.js
│       ├── layout/AppLayout.vue # 侧边栏 + 顶栏
│       ├── router/              # index.js（路由）、menu.js（五大菜单）
│       └── views/               # Dashboard、master-data/*、monitor/*、Placeholder
├── docs/                        # 四份交付文档
├── scripts/gen_sql_from_excel.py# Excel → data.sql 生成器
└── 箱包BOM与物料主数据模板.xlsx   # 业务数据模板（数据源）
```

## 接口清单

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/v1/work-orders/{workOrderNo} | 工单详情（原工程模拟数据） |
| GET | /api/v1/materials | 物料分页：keyword、materialGroup、procurementType、page、size |
| GET/PUT/DELETE | /api/v1/materials/{code} | 物料详情 / 修改 / 删除（被 BOM 引用时拒绝删除） |
| POST | /api/v1/materials | 新增物料 |
| GET | /api/v1/boms?parentCode= | 单层 BOM |
| GET | /api/v1/boms/{code}/tree | 多级展开 |
| GET | /api/v1/boms/{code}/requirements?quantity= | 物料需求（含各级损耗） |
| POST | /api/v1/imports/bom-material | 上传 Excel 模板导入 |
| GET | /api/v1/monitor/operation-logs | 操作日志分页 |

## 自动化资产

| 名称 | 位置 | 用途 |
|---|---|---|
| gen_sql_from_excel | scripts/gen_sql_from_excel.py | Excel 模板 → data.sql，模板变更后重跑 |
| CI | .github/workflows/ci.yml | push 自动编译测试 |
