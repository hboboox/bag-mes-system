# 箱包企业制造执行系统（Bag MES）

[![CI](https://github.com/hboboox/bag-mes-system/actions/workflows/ci.yml/badge.svg)](https://github.com/hboboox/bag-mes-system/actions/workflows/ci.yml)

面向箱包企业的轻量级 MES，打通“计划（排产）— 执行（派工 / 报工）— 核算（薪资）”业务闭环。功能包括：物料与多级 BOM、齐套检查、`HYBRID_EDD_SPT` 智能排产、车间派工与报工审核、可配置计件 / 计时薪资、AOP 接口耗时与审计日志，以及 Vue 3 可视化前端。

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 21 · Spring Boot 4.0.0 · MyBatis-Plus 3.5.19 · MySQL 8（8.0.16+）· Apache POI · Spring AOP |
| 前端 | Vue 3 · Vite · Element Plus · Axios · Vue Router |
| 工程 | JUnit 5 + H2 · GitHub Actions（后端测试、前端构建、真实 MySQL 8.4 建表与集成测试） |

## 目录

| 路径 | 说明 |
|---|---|
| `backend/` | Spring Boot 后端；建表与种子脚本在 `backend/src/main/resources/db/01~04_*.sql` |
| `frontend/` | Vue 3 前端 |
| `docs/` | 4 份交付文档、接口约定、截图（`docs/assets/final/`）与实验三证据 |
| `scripts/` | `gen_sql_from_excel.py`（Excel → 种子 SQL）、`demo_flow.py`（演示数据一键灌入） |
| `.context/` | 项目状态、架构决策 ADR-001~012、仓库地图 |

交付文档：

1. [需求规格说明书](docs/01-需求规格说明书.md)
2. [系统与数据库设计文档](docs/02-系统与数据库设计文档.md)
3. [系统测试报告](docs/03-系统测试报告.md)
4. [AI 使用与批判性审查记录](docs/04-AI使用与批判性审查记录.md)

## 运行前准备

| 软件 | 版本 |
|---|---|
| JDK | 21 |
| Node.js | 20 或 22 |
| MySQL | 8.0.16 及以上（CHECK 约束才生效） |
| Python | 3.9+（仅演示脚本需要） |

Maven 不用单独安装，仓库自带 `mvnw`。

## Windows 一键脚本（`scripts/local/`）

先把数据库密码设为用户级环境变量，只需设置一次，之后打开的新终端都能读到：

```powershell
[Environment]::SetEnvironmentVariable('MES_DB_PASSWORD', (Read-Host 'MySQL root 密码'), 'User')
```

| 操作 | 命令 |
|---|---|
| 初始化数据库：建库、按 01~04 执行脚本，并核对 23 张表和种子数据 | `powershell -ExecutionPolicy Bypass -File scripts\local\init-db.ps1` |
| 后台启动后端（:8080）和前端（:5173），连接 MySQL | `powershell -ExecutionPolicy Bypass -File scripts\local\start.ps1` |
| 不连 MySQL，改用 H2 内存库启动（重启后数据清空） | `powershell -ExecutionPolicy Bypass -File scripts\local\start.ps1 -H2` |
| 停止前后端 | `powershell -ExecutionPolicy Bypass -File scripts\local\stop.ps1` |

日志写在 `%LOCALAPPDATA%\bag-mes\logs\` 下的 `backend.log` 和 `frontend.log`。

下面是手工逐步操作的方式。

## 1. 初始化 MySQL（按 01 → 02 → 03 → 04 顺序）

四个脚本都可以重复执行（`CREATE TABLE IF NOT EXISTS` + `INSERT … WHERE NOT EXISTS`），执行后应有 23 张表。

PowerShell：

```powershell
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS bag_mes DEFAULT CHARACTER SET utf8mb4"
foreach ($f in "01_schema_scheduling","02_schema_material_bom","03_schema_closed_loop","04_data_seed") {
  Get-Content -Raw -Encoding UTF8 "backend/src/main/resources/db/$f.sql" | mysql -uroot -p --default-character-set=utf8mb4 bag_mes
}
```

Bash：

```bash
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS bag_mes DEFAULT CHARACTER SET utf8mb4"
for f in 01_schema_scheduling 02_schema_material_bom 03_schema_closed_loop 04_data_seed; do
  mysql -uroot -p --default-character-set=utf8mb4 bag_mes < backend/src/main/resources/db/$f.sql
done
```

已有实验二 / 三数据库的升级脚本见 `backend/src/main/resources/db/migration/`。

## 2. 启动后端（http://localhost:8080）

数据库密码只通过环境变量 `MES_DB_PASSWORD` 传入，不要写进配置文件。连接地址和用户名默认为 `127.0.0.1:3306/bag_mes`、`root`，可以用 `MES_DB_URL`、`MES_DB_USERNAME` 覆盖。

PowerShell：

```powershell
cd backend
$env:MES_DB_PASSWORD = "你的密码"
.\mvnw.cmd spring-boot:run
```

Bash：

```bash
cd backend
MES_DB_PASSWORD=你的密码 ./mvnw spring-boot:run
```

**没有 MySQL 时**，可以用 H2 内存库启动。它会自动执行 01~04 脚本，重启后数据清空：

```bash
cd backend
./mvnw spring-boot:test-run -Dspring-boot.run.profiles=test
```

## 3. 启动前端（http://localhost:5173）

```bash
cd frontend
npm install
npm run dev
```

Vite 会把 `/api` 请求代理到 8080 端口。

## 4. 演示步骤

后端和前端都启动后，可以先用脚本灌入一套演示数据，也可以全部在页面上手工操作。

```bash
PYTHONIOENCODING=utf-8 python scripts/demo_flow.py
```

脚本只调用公开接口。它会依次完成：

1. 为 DEMO-BAG-001/002 排产并发布，生成 12 张派工单。
2. 提交裁剪报工（120 = 115 合格 + 5 次品，带异常说明）并审核通过。
3. 启用薪资规则，并核算 2026-12，合计 231.50。
4. 留下一条待审核的缝纫报工，供现场演示审核。

同一个库只能运行一次。

在浏览器中按下面的顺序演示完整闭环：

| 步骤 | 菜单 | 操作 | 观察点 |
|---|---|---|---|
| 1 | 基础数据与 BOM → BOM 清单 | 依次输入 F-001 / F-002 / F-003 | 三款成品的三级 BOM 树，含损耗用量 |
| 2 | 基础数据与 BOM → 工单与资源看板 | 右上角「新建工单」选 F-002、120 件 → 查看弹出的 6 道工艺路线与自动齐套结果；再建一张 F-001、600 件 → 到「物料主数据」把车缝线 M08-001「入库/调整」补足 → 回看板「BOM / 齐套」重新校验 | 种子库带期初库存，常规单建单即“已齐套”；600 件大单建单即判缺料并列出缺口，入库后齐套通过。把某物料盘点为 0 会弹出被降级为缺料的工单号 |
| 3 | 智能排产 → 智能排产工作台 | 看「工艺路线摘要」列并展开工单查看 6 道工序 → 勾选不同产品的已齐套工单 → 设置计划窗口 2026-12-01 至 12-10、换型惩罚 10 分钟 → 策略对照 → 正式排产 → 发布 | HYBRID 与 FIFO 指标对比；ECharts 设备甘特图（交期红线、悬停看分配理由）；发布后显示生成的派工单数 |
| 4 | 车间执行 → 派工与报工台 | 选择裁剪派工单报工，再以班组长身份审核 | 合格 + 次品必须等于报工数；合格数达标后自动完工，后道工序解锁 |
| 5 | 薪资核算 → 薪资规则与核算中心 | 新建计件规则并启用 → 核算 2026-12 → 再次核算 | 明细和员工汇总；再次核算新增 0 条 |
| 6 | 系统监控 → 接口耗时与审计日志 | 按 traceId 或路径筛选 | 每个请求的耗时、结果码、traceId |

页面截图见 `docs/assets/final/`。

## 5. 测试

```bash
cd backend
./mvnw verify
```

使用 H2 内存库，不需要本地 MySQL。共 82 个测试：本机执行 78 个，另外 4 个 MySQL 专用测试会被跳过（CI 在 MySQL 8.4 上执行）。

在真实 MySQL 上运行那 4 个测试（需要先完成第 1 步，库名为 `bag_mes`）：

```bash
MES_TEST_MYSQL=true MES_DB_PASSWORD=你的密码 ./mvnw test -Dtest='MySql*Test'
```

CI 每次 push 时会在 MySQL 8.4 上执行这一步。测试明细见[系统测试报告](docs/03-系统测试报告.md)。
