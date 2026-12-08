# PROJECT_STATE — 项目全局状态

> 冷启动先读本文件与 `REPO_MAP.md`。每完成一个 WBS 工作包更新一次。

## 1. 项目概况

| 项 | 内容 |
|---|---|
| 项目 | 箱包企业制造执行系统（MES），课程期末项目 |
| 远程仓库 | https://github.com/hboboox/bag-mes-system |
| 后端 | Java 21 · Spring Boot 4.0.0 · MyBatis-Plus 3.5.19 · MySQL 8 · Apache POI 5.5.1 |
| 前端 | Vue 3 · Vite · Element Plus · Axios · Vue Router |
| 包结构 | `com.example.mes`（controller / service / mapper / entity / dto / vo / common / config / aspect） |
| 接口规范 | 前缀 `/api/v1/`；统一响应 `Result<T>{code, status, message, data}`（**结构冻结，不得修改**） |
| CI | GitHub Actions：后端 `mvnw verify`（H2）+ MySQL 8 脚本校验 + 前端 `vite build` |

## 2. 当前阶段

**阶段 0：工程基建（已完成）**

- [x] `mes/` 工程规范化为 `backend/`，补齐依赖与分层
- [x] 全局异常处理 `GlobalExceptionHandler`、AOP 耗时监控 + 操作日志审计 `ApiLogAspect`
- [x] 解析 Excel 模板 → `db/schema.sql`、`db/data.sql`（67 物料 / 41 BOM）
- [x] 物料主数据 CRUD、BOM 多级展开、物料需求计算、Excel 导入接口
- [x] 前端骨架：五大菜单、物料/BOM/导入/操作日志页面
- [x] 交付文档模板（docs/01~04）、CI 流水线

**下一阶段：阶段 1 需求细化与工艺路线建模**（见 `WBS.md` 2.x）

## 3. 关键约束

1. `Result<T>` 的 4 个字段与静态工厂方法签名不得改动（老师提供的接口契约）。
2. `mes_material` / `mes_bom` 字段名严格对齐模板「MES导入字段对照」Sheet。
3. 数量计算一律 `BigDecimal` + `HALF_UP`，含损耗用量保留 3 位小数。
4. 数据库密码只走环境变量 `MES_DB_PASSWORD`，禁止提交到仓库。

## 4. 本地运行

```bash
# 1) 建库并导入初始化数据
mysql -uroot -p -e "CREATE DATABASE bag_mes DEFAULT CHARACTER SET utf8mb4"
mysql -uroot -p bag_mes < backend/src/main/resources/db/schema.sql
mysql -uroot -p bag_mes < backend/src/main/resources/db/data.sql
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
