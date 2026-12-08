# 箱包企业制造执行系统（Bag MES）

[![CI](https://github.com/hboboox/bag-mes-system/actions/workflows/ci.yml/badge.svg)](https://github.com/hboboox/bag-mes-system/actions/workflows/ci.yml)

面向箱包企业的轻量级 MES：基础主数据（物料 / BOM）、智能排产、车间报工、薪资核算、系统监控。

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 21 · Spring Boot 4.0.0 · MyBatis-Plus 3.5.19 · MySQL 8 · Apache POI 5.5.1 · Spring AOP |
| 前端 | Vue 3 · Vite · Element Plus · Axios · Vue Router |
| 工程 | GitHub Actions CI · H2 集成测试 · MySQL 8 脚本校验 |

## 目录

| 路径 | 说明 |
|---|---|
| `backend/` | Spring Boot 后端（`com.example.mes`，接口前缀 `/api/v1/`，统一响应 `Result<T>`） |
| `frontend/` | Vue 3 管理后台 |
| `docs/` | 需求规格说明书、系统与数据库设计、测试报告、AI 使用与批判性审查记录 |
| `.context/` | 项目状态、架构决策（ADR）、任务拆解（WBS）、仓库地图 |
| `scripts/` | Excel 模板 → 初始化 SQL 生成脚本 |

## 快速开始

```bash
# 数据库
mysql -uroot -p -e "CREATE DATABASE bag_mes DEFAULT CHARACTER SET utf8mb4"
for f in 01_schema_scheduling 02_schema_material_bom 03_schema_closed_loop 04_data_seed; do
  mysql -uroot -p --default-character-set=utf8mb4 bag_mes < backend/src/main/resources/db/$f.sql
done   # 四个脚本都可重复执行（IF NOT EXISTS + NOT EXISTS 去重）

# 后端（http://localhost:8080）
cd backend
MES_DB_PASSWORD=你的密码 ./mvnw spring-boot:run      # Windows: set MES_DB_PASSWORD=... && mvnw.cmd spring-boot:run

# 前端（http://localhost:5173，/api 自动代理到 8080）
cd frontend
npm install
npm run dev
```

## 测试

```bash
cd backend && ./mvnw verify   # H2 内存库，无需本地 MySQL/Redis
```
