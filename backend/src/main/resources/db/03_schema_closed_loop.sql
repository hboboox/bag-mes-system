-- =============================================================
-- 03 业务闭环 4 张表：排产结果 → 派工 → 报工 → 计薪
-- 依赖 01（work_order / operation / equipment / worker / scheduling_result_detail）
-- 风格与 01 一致：CREATE TABLE IF NOT EXISTS、无 DROP、DATETIME(3)、created_at/updated_at、
--                 ON DELETE RESTRICT、CHECK 枚举、复合外键保证跨表一致
--
-- 一致性设计（数据库层强制，而不是只靠 Service）：
--   work_dispatch      (operation_id, work_order_id) → operation(id, work_order_id)        复用 01 的 uk_operation_owner
--   production_report  (work_dispatch_id, work_order_id, operation_id, worker_id)
--                        → work_dispatch(id, work_order_id, operation_id, worker_id)       报工的工单/工序/人员必须与派工单一致
--   salary_settlement  (production_report_id, worker_id) → production_report(id, worker_id) 结算人员必须是报工人员
--   salary_rule        active_rule_code 唯一：同一规则编码同时只能有一个启用版本（沿用 01 中 active_fingerprint 的做法）
-- =============================================================

-- ---------------------------------------------------------
-- 1. 车间派工单
-- ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS `work_dispatch` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '派工单主键',
  dispatch_no VARCHAR(50) NOT NULL COMMENT '派工单业务编号',
  scheduling_result_detail_id BIGINT NOT NULL COMMENT '来源排产明细 → scheduling_result_detail.id（仅 SCHEDULED 行可派工；唯一，一条明细只生成一张派工单）',
  work_order_id BIGINT NOT NULL COMMENT '工单 → work_order.id',
  operation_id BIGINT NOT NULL COMMENT '工序 → operation.id（须属于同一工单）',
  equipment_id BIGINT NOT NULL COMMENT '设备 → equipment.id',
  worker_id BIGINT NOT NULL COMMENT '操作工 → worker.id',
  dispatch_qty INT NOT NULL COMMENT '派工数量（件）',
  plan_start_time DATETIME(3) NOT NULL COMMENT '计划开始（上海本地时间）',
  plan_end_time DATETIME(3) NOT NULL COMMENT '计划结束',
  status VARCHAR(20) NOT NULL COMMENT '派工状态：PENDING 待下发 / DISPATCHED 已下发 / IN_PROGRESS 生产中 / COMPLETED 已完工 / CANCELLED 已取消',
  remark VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_dispatch_no (dispatch_no),
  UNIQUE KEY uk_dispatch_owner (id, work_order_id, operation_id, worker_id),
  UNIQUE KEY uk_dispatch_detail (scheduling_result_detail_id),
  KEY idx_dispatch_worker_status (worker_id, status, plan_start_time),
  KEY idx_dispatch_equipment_window (equipment_id, plan_start_time, plan_end_time),
  CONSTRAINT fk_dispatch_detail FOREIGN KEY (scheduling_result_detail_id) REFERENCES scheduling_result_detail(id) ON DELETE RESTRICT,
  CONSTRAINT fk_dispatch_order FOREIGN KEY (work_order_id) REFERENCES work_order(id) ON DELETE RESTRICT,
  CONSTRAINT fk_dispatch_operation FOREIGN KEY (operation_id, work_order_id) REFERENCES operation(id, work_order_id) ON DELETE RESTRICT,
  CONSTRAINT fk_dispatch_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id) ON DELETE RESTRICT,
  CONSTRAINT fk_dispatch_worker FOREIGN KEY (worker_id) REFERENCES worker(id) ON DELETE RESTRICT,
  CONSTRAINT ck_dispatch_qty CHECK (dispatch_qty BETWEEN 1 AND 1000000),
  CONSTRAINT ck_dispatch_window CHECK (plan_end_time > plan_start_time),
  CONSTRAINT ck_dispatch_status CHECK (status IN ('PENDING','DISPATCHED','IN_PROGRESS','COMPLETED','CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='车间派工单';

-- ---------------------------------------------------------
-- 2. 车间报工单
-- ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS `production_report` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '报工单主键',
  report_no VARCHAR(50) NOT NULL COMMENT '报工单业务编号',
  work_dispatch_id BIGINT NOT NULL COMMENT '派工单 → work_dispatch.id',
  work_order_id BIGINT NOT NULL COMMENT '工单（须与派工单一致）',
  operation_id BIGINT NOT NULL COMMENT '工序（须与派工单一致）',
  worker_id BIGINT NOT NULL COMMENT '操作工（须与派工单一致）',
  actual_start_time DATETIME(3) NOT NULL COMMENT '实际开工',
  actual_end_time DATETIME(3) NOT NULL COMMENT '实际完工',
  actual_work_hours DECIMAL(8,2) NOT NULL COMMENT '实际工时（小时，扣除休息）',
  report_qty INT NOT NULL COMMENT '报工总数',
  qualified_qty INT NOT NULL COMMENT '合格数',
  defect_qty INT NOT NULL COMMENT '次品数',
  abnormal_flag BOOLEAN NOT NULL DEFAULT FALSE COMMENT '异常标记（停机、来料不良等）',
  abnormal_desc VARCHAR(500) NULL COMMENT '异常说明，abnormal_flag=TRUE 时必填',
  audit_status VARCHAR(20) NOT NULL COMMENT '审核状态：PENDING 待审核 / APPROVED 已通过 / REJECTED 已驳回',
  audited_by VARCHAR(100) NULL COMMENT '审核人',
  audited_at DATETIME(3) NULL COMMENT '审核时间',
  audit_comment VARCHAR(500) NULL COMMENT '审核意见',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_report_no (report_no),
  UNIQUE KEY uk_report_owner (id, worker_id),
  KEY idx_report_dispatch (work_dispatch_id),
  KEY idx_report_worker_time (worker_id, actual_end_time),
  KEY idx_report_audit (audit_status, created_at),
  CONSTRAINT fk_report_dispatch FOREIGN KEY (work_dispatch_id, work_order_id, operation_id, worker_id)
    REFERENCES work_dispatch(id, work_order_id, operation_id, worker_id) ON DELETE RESTRICT,
  CONSTRAINT fk_report_operation FOREIGN KEY (operation_id, work_order_id) REFERENCES operation(id, work_order_id) ON DELETE RESTRICT,
  CONSTRAINT fk_report_worker FOREIGN KEY (worker_id) REFERENCES worker(id) ON DELETE RESTRICT,
  CONSTRAINT ck_report_window CHECK (actual_end_time > actual_start_time),
  CONSTRAINT ck_report_hours CHECK (actual_work_hours > 0),
  CONSTRAINT ck_report_qty CHECK (report_qty BETWEEN 1 AND 1000000 AND qualified_qty >= 0 AND defect_qty >= 0
                                  AND qualified_qty + defect_qty = report_qty),
  CONSTRAINT ck_report_abnormal CHECK (abnormal_flag IN (FALSE,TRUE) AND (abnormal_flag = FALSE OR abnormal_desc IS NOT NULL)),
  CONSTRAINT ck_report_audit CHECK (audit_status IN ('PENDING','APPROVED','REJECTED')
                                    AND (audit_status = 'PENDING' OR audited_at IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='车间报工单';

-- ---------------------------------------------------------
-- 3. 薪资规则（版本化：调价 = 新增版本并停用旧版本，历史结算继续指向旧版本行）
--    计薪模式：PIECE 计件（合格数 × 计件单价）/ TIME 计时（实际工时 × 计时费率）/ MIXED 两者相加
--    适用工序 operation_code 取值同 operation.operation_code（CUT/SEW/GLUE/ASSEMBLE/QC/PACK…），NULL 表示通用
-- ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS `salary_rule` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '规则版本主键（结算明细引用本列）',
  rule_code VARCHAR(50) NOT NULL COMMENT '规则编码（跨版本不变）',
  rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
  pay_mode VARCHAR(20) NOT NULL COMMENT '计薪模式：PIECE / TIME / MIXED',
  operation_code VARCHAR(40) NULL COMMENT '适用工序代码，NULL 表示通用',
  piece_price DECIMAL(12,4) NULL COMMENT '计件单价（元/合格件）',
  hourly_rate DECIMAL(12,2) NULL COMMENT '计时费率（元/小时）',
  defect_deduct_price DECIMAL(12,4) NOT NULL DEFAULT 0 COMMENT '次品扣款单价（元/件）',
  version_no INT NOT NULL COMMENT '版本号，从 1 开始',
  enabled BOOLEAN NOT NULL COMMENT '启用状态',
  active_rule_code VARCHAR(50) NULL COMMENT '启用时等于 rule_code、停用时置空；唯一约束保证同编码只有一个启用版本',
  effective_from DATETIME(3) NOT NULL COMMENT '生效时间',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_rule_version (rule_code, version_no),
  UNIQUE KEY uk_rule_active (active_rule_code),
  KEY idx_rule_operation (operation_code, enabled),
  CONSTRAINT ck_rule_mode CHECK (pay_mode IN ('PIECE','TIME','MIXED')),
  CONSTRAINT ck_rule_price CHECK (
    (pay_mode = 'PIECE' AND piece_price IS NOT NULL)
    OR (pay_mode = 'TIME' AND hourly_rate IS NOT NULL)
    OR (pay_mode = 'MIXED' AND piece_price IS NOT NULL AND hourly_rate IS NOT NULL)),
  CONSTRAINT ck_rule_nonneg CHECK ((piece_price IS NULL OR piece_price >= 0)
    AND (hourly_rate IS NULL OR hourly_rate >= 0) AND defect_deduct_price >= 0),
  CONSTRAINT ck_rule_version CHECK (version_no > 0),
  CONSTRAINT ck_rule_active CHECK ((enabled = TRUE AND active_rule_code = rule_code)
    OR (enabled = FALSE AND active_rule_code IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='薪资规则';

-- ---------------------------------------------------------
-- 4. 薪资结算明细（一张报工单只结算一次；实发 = 计件 + 计时 − 扣款）
-- ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS `salary_settlement` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '结算明细主键',
  worker_id BIGINT NOT NULL COMMENT '操作工 → worker.id（须为报工人员）',
  production_report_id BIGINT NOT NULL COMMENT '报工单 → production_report.id（仅 APPROVED 可结算，Service 校验）',
  salary_rule_id BIGINT NOT NULL COMMENT '规则版本 → salary_rule.id',
  settle_period CHAR(7) NOT NULL COMMENT '核算周期 YYYY-MM',
  piece_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '计件金额',
  time_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '计时金额',
  deduct_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '扣款金额（次品扣款）',
  total_amount DECIMAL(12,2) NOT NULL COMMENT '实发总额',
  status VARCHAR(20) NOT NULL COMMENT '结算状态：DRAFT 草稿 / CONFIRMED 已确认 / PAID 已发放',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_settlement_report (production_report_id),
  KEY idx_settlement_worker_period (worker_id, settle_period),
  KEY idx_settlement_rule (salary_rule_id),
  CONSTRAINT fk_settlement_report FOREIGN KEY (production_report_id, worker_id) REFERENCES production_report(id, worker_id) ON DELETE RESTRICT,
  CONSTRAINT fk_settlement_worker FOREIGN KEY (worker_id) REFERENCES worker(id) ON DELETE RESTRICT,
  CONSTRAINT fk_settlement_rule FOREIGN KEY (salary_rule_id) REFERENCES salary_rule(id) ON DELETE RESTRICT,
  CONSTRAINT ck_settlement_period CHECK (CHAR_LENGTH(settle_period) = 7 AND SUBSTRING(settle_period, 5, 1) = '-'
                                         AND SUBSTRING(settle_period, 6, 2) BETWEEN '01' AND '12'),
  CONSTRAINT ck_settlement_amount CHECK (piece_amount >= 0 AND time_amount >= 0 AND deduct_amount >= 0
                                         AND total_amount = piece_amount + time_amount - deduct_amount),
  CONSTRAINT ck_settlement_status CHECK (status IN ('DRAFT','CONFIRMED','PAID'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='薪资结算明细';
