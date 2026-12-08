-- 已有库升级：操作日志增加链路追踪号（新库直接执行 02 即可）。只执行一次，不自动执行。
ALTER TABLE mes_operation_log
  ADD COLUMN trace_id VARCHAR(64) NULL COMMENT '链路追踪号（AccessLogFilter 生成，响应头 X-Trace-Id）' AFTER client_ip,
  ADD KEY idx_oplog_trace (trace_id);
