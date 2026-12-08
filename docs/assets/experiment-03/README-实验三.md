# 实验三复现与证据

实验二源码副本在 mes-scheduling。Maven 坐标和 Java 17 编译目标沿用原工程。
可执行 JAR 位于同目录。数据库仍为 15 张表，状态约束增加 COMPLETED。
全新实例使用 database/schema.sql 和 data.sql。已有实验二数据先复制到独立库，再执行可选 migration-exp03.sql。

在本地三个终端依次执行：

```powershell
python database/lab_runtime.py db --runtime-dir ./work/mysql-exp03
python database/lab_runtime.py app --runtime-dir ./work/mysql-exp03
python database/lab_runtime.py http-tests --runtime-dir ./work/mysql-exp03
```

可用 --mysql-bin 和 --java-home 指定安装目录。实验实例监听 127.0.0.1:13306，应用监听 127.0.0.1:18080。
每次完整对照使用全新实验目录，不与之前运行的已排任务共用同一排程窗口。保留原证据时，在解压副本里执行回归。
结束先停止应用，再执行 `python database/lab_runtime.py stop-db --runtime-dir ./work/mysql-exp03`。

源码构建使用 `mvn -f mes-scheduling/pom.xml package`。运行继承的 MySQL JUnit 集成测试时设 MES_TEST_MYSQL=true，
同时配置 MES_DB_URL、MES_DB_USER 和 MES_DB_PASSWORD，密码不写入源码。

- evidence/summary.json：同输入双策略指标及执行摘要。
- evidence/http.json：53 条原始请求和响应，包括 traceId、HTTP 状态、延迟与对照快照。
- evidence/mysql-results.tsv：MySQL 版本、15 张表、两张结果表、快照计数、分配与冲突记录。
- evidence/spring-boot.log：HTTP 与执行日志。evidence/junit-build.log：实际 Maven 和 JUnit 输出。
- architecture.puml：报告中的架构图源文件。

POST /api/scheduling-tasks/{id}/compare 对 PENDING 任务预览推荐策略与 FIFO，不写结果。
POST /api/scheduling-tasks/{id}/execute 正式执行推荐策略，结果主从行和 COMPLETED 同事务提交。
GET /api/scheduling-tasks/{id}/results 支持 workOrderId、equipmentId、date、limit、offset。
已有排程按 FEASIBLE 版本作为资源占用，INFEASIBLE 版本只用于诊断。
完成任务保留工单占用。紧急工单单独提交，在既有安排之外寻找空档，超出窗口时保存冲突原因。
