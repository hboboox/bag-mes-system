-- =============================================================
-- 01 排产核心 15 张表：实验三 database/schema.sql 原样继承（含 scheduling_task 的 COMPLETED 状态约束）
-- 原文件存档：docs/assets/experiment-03/database/schema.sql
-- 执行顺序：01 → 02 → 03 → 04；MySQL >= 8.0.16（CHECK 约束生效）
-- 与原文件的差异（仅为让 H2 测试库也能执行，在 MySQL 上语义完全等价）：
--   1. 去掉首行 SET NAMES utf8mb4；用 mysql 客户端导入时请加 --default-character-set=utf8mb4
--   2. BOOLEAN 列的 CHECK 把 0/1 写成 FALSE/TRUE（MySQL 中 FALSE=0、TRUE=1，H2 不允许 BOOLEAN 与整数比较）：
--      ck_order_material、ck_param_priority、ck_param_flags 三处
-- 架构评审后的扩展（2026-12-08，ADR-012）：
--   3. work_order 增加可空列 product_code（关联 mes_bom.parent_code）及索引 idx_order_product；
--      不加外键：mes_material 在 02 才建表，且实验二/三存量工单没有产品编码
--   4. ck_result_status 增加 PUBLISHED（排产结果发布后生成派工单）
--   已有库升级见 db/migration/V20261208__work_order_product_code_result_published.sql
-- =============================================================
-- 模拟实验专用；无DROP、TRUNCATE。首次导入前选择专用库。MySQL >= 8.0.16

CREATE TABLE IF NOT EXISTS `work_order` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '工单主键',
  order_no VARCHAR(50) NOT NULL COMMENT '工单业务编号',
  product_name VARCHAR(100) NOT NULL COMMENT '箱包产品名',
  product_code VARCHAR(50) NULL COMMENT '产品编码（关联 mes_bom.parent_code）',
  quantity INT NOT NULL COMMENT '整批件数',
  priority TINYINT NOT NULL COMMENT '1最低5最高',
  due_date DATETIME(3) NOT NULL COMMENT '上海本地交期',
  material_ready BOOLEAN NOT NULL COMMENT '模拟齐料标志',
  status VARCHAR(20) NOT NULL COMMENT 'DRAFT RELEASED CANCELLED',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_order_selection (status,material_ready,priority DESC,due_date ASC,id ASC),
  KEY idx_order_product (product_code),
  CONSTRAINT ck_order_qty CHECK (quantity BETWEEN 1 AND 1000000),
  CONSTRAINT ck_order_priority CHECK (priority BETWEEN 1 AND 5),
  CONSTRAINT ck_order_material CHECK (material_ready IN (FALSE,TRUE)),
  CONSTRAINT ck_order_status CHECK (status IN ('DRAFT','RELEASED','CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `operation` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  work_order_id BIGINT NOT NULL,
  operation_code VARCHAR(40) NOT NULL COMMENT 'CUT SEW GLUE ASSEMBLE QC PACK',
  operation_name VARCHAR(100) NOT NULL,
  sequence_no INT NOT NULL,
  standard_processing_time DECIMAL(12,3) NOT NULL COMMENT '整批总加工分钟',
  predecessor_operation_id BIGINT NULL,
  required_skill_code VARCHAR(40) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_operation_sequence (work_order_id,sequence_no),
  UNIQUE KEY uk_operation_code (work_order_id,operation_code),
  UNIQUE KEY uk_operation_owner (id,work_order_id),
  CONSTRAINT fk_operation_order FOREIGN KEY (work_order_id) REFERENCES work_order(id) ON DELETE RESTRICT,
  CONSTRAINT fk_operation_predecessor FOREIGN KEY (predecessor_operation_id,work_order_id) REFERENCES operation(id,work_order_id) ON DELETE RESTRICT,
  CONSTRAINT ck_operation_time CHECK (standard_processing_time > 0),
  CONSTRAINT ck_operation_chain CHECK ((sequence_no=1 AND predecessor_operation_id IS NULL) OR (sequence_no>1 AND predecessor_operation_id IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `equipment` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  equipment_code VARCHAR(50) NOT NULL,
  equipment_name VARCHAR(100) NOT NULL,
  equipment_type VARCHAR(40) NOT NULL,
  status VARCHAR(20) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_equipment_code (equipment_code),
  CONSTRAINT ck_equipment_status CHECK (status IN ('AVAILABLE','MAINTENANCE','DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `shift` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  shift_code VARCHAR(50) NOT NULL,
  start_time DATETIME(3) NOT NULL,
  end_time DATETIME(3) NOT NULL,
  status VARCHAR(20) NOT NULL,
  UNIQUE KEY uk_shift_code (shift_code),
  CONSTRAINT ck_shift_window CHECK (end_time>start_time),
  CONSTRAINT ck_shift_status CHECK (status IN ('ACTIVE','INACTIVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `scheduling_task` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  task_no VARCHAR(50) NOT NULL,
  request_key VARCHAR(80) NOT NULL,
  active_fingerprint CHAR(64) NULL COMMENT '取消后置空，保留历史',
  strategy_type VARCHAR(30) NOT NULL,
  param_snapshot JSON NOT NULL,
  selection_snapshot JSON NOT NULL,
  status VARCHAR(20) NOT NULL,
  plan_start_time DATETIME(3) NOT NULL,
  plan_end_time DATETIME(3) NOT NULL,
  remark VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_task_no (task_no),
  UNIQUE KEY uk_task_request (request_key),
  UNIQUE KEY uk_task_active (active_fingerprint),
  KEY idx_task_status_time (status,created_at),
  CONSTRAINT ck_task_strategy CHECK (strategy_type='HYBRID_EDD_SPT'),
  CONSTRAINT ck_task_window CHECK (plan_end_time>plan_start_time),
  CONSTRAINT ck_task_status CHECK (status IN ('PENDING','CANCELLED','COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `scheduling_strategy_param` (
  task_id BIGINT NOT NULL PRIMARY KEY,
  priority_first BOOLEAN NOT NULL,
  due_date_tolerance_minutes INT NOT NULL,
  setup_penalty_minutes INT NOT NULL,
  balance_load BOOLEAN NOT NULL,
  minimize_idle BOOLEAN NOT NULL,
  CONSTRAINT fk_param_task FOREIGN KEY (task_id) REFERENCES scheduling_task(id) ON DELETE RESTRICT,
  CONSTRAINT ck_param_priority CHECK (priority_first=TRUE),
  CONSTRAINT ck_param_tolerance CHECK (due_date_tolerance_minutes=0),
  CONSTRAINT ck_param_setup CHECK (setup_penalty_minutes BETWEEN 0 AND 480),
  CONSTRAINT ck_param_flags CHECK (balance_load IN (FALSE,TRUE) AND minimize_idle IN (FALSE,TRUE))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `task_work_order` (
  task_id BIGINT NOT NULL,
  work_order_id BIGINT NOT NULL,
  PRIMARY KEY (task_id,work_order_id),
  CONSTRAINT fk_task_order_task FOREIGN KEY (task_id) REFERENCES scheduling_task(id) ON DELETE RESTRICT,
  CONSTRAINT fk_task_order_order FOREIGN KEY (work_order_id) REFERENCES work_order(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `work_order_reservation` (
  work_order_id BIGINT NOT NULL PRIMARY KEY,
  task_id BIGINT NOT NULL,
  CONSTRAINT fk_reservation_order FOREIGN KEY (work_order_id) REFERENCES work_order(id) ON DELETE RESTRICT,
  CONSTRAINT fk_reservation_task FOREIGN KEY (task_id) REFERENCES scheduling_task(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `equipment_operation_capability` (
  equipment_id BIGINT NOT NULL,
  operation_code VARCHAR(40) NOT NULL,
  speed_factor DECIMAL(8,3) NOT NULL DEFAULT 1.000,
  PRIMARY KEY (equipment_id,operation_code),
  CONSTRAINT fk_capability_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id) ON DELETE RESTRICT,
  CONSTRAINT ck_capability_speed CHECK (speed_factor>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `equipment_shift` (
  equipment_id BIGINT NOT NULL,
  shift_id BIGINT NOT NULL,
  PRIMARY KEY (equipment_id,shift_id),
  CONSTRAINT fk_equipment_shift_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id) ON DELETE RESTRICT,
  CONSTRAINT fk_equipment_shift_shift FOREIGN KEY (shift_id) REFERENCES shift(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `worker` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  worker_code VARCHAR(40) NOT NULL,
  worker_name VARCHAR(100) NOT NULL,
  status VARCHAR(20) NOT NULL,
  UNIQUE KEY uk_worker_code (worker_code),
  CONSTRAINT ck_worker_status CHECK (status IN ('AVAILABLE','DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `worker_skill` (
  worker_id BIGINT NOT NULL,
  skill_code VARCHAR(40) NOT NULL,
  valid_until DATETIME(3) NOT NULL,
  PRIMARY KEY (worker_id,skill_code),
  CONSTRAINT fk_worker_skill FOREIGN KEY (worker_id) REFERENCES worker(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `worker_shift` (
  worker_id BIGINT NOT NULL,
  shift_id BIGINT NOT NULL,
  PRIMARY KEY (worker_id,shift_id),
  CONSTRAINT fk_worker_shift_worker FOREIGN KEY (worker_id) REFERENCES worker(id) ON DELETE RESTRICT,
  CONSTRAINT fk_worker_shift_shift FOREIGN KEY (shift_id) REFERENCES shift(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `scheduling_result` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  task_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  algorithm_version VARCHAR(50) NOT NULL,
  input_snapshot JSON NOT NULL,
  scheduling_status VARCHAR(20) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_result_version (task_id,version_no),
  CONSTRAINT fk_result_task FOREIGN KEY (task_id) REFERENCES scheduling_task(id) ON DELETE RESTRICT,
  CONSTRAINT ck_result_version CHECK (version_no>0),
  CONSTRAINT ck_result_status CHECK (scheduling_status IN ('DRAFT','FEASIBLE','INFEASIBLE','PUBLISHED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `scheduling_result_detail` (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  result_id BIGINT NOT NULL,
  work_order_id BIGINT NOT NULL,
  operation_id BIGINT NOT NULL,
  equipment_id BIGINT NULL,
  worker_id BIGINT NULL,
  start_time DATETIME(3) NULL,
  end_time DATETIME(3) NULL,
  scheduling_status VARCHAR(20) NOT NULL,
  conflict_reason VARCHAR(1000) NULL,
  allocation_reason VARCHAR(1000) NULL,
  UNIQUE KEY uk_result_operation (result_id,operation_id),
  KEY idx_result_equipment_window (equipment_id,start_time,end_time),
  CONSTRAINT fk_detail_result FOREIGN KEY (result_id) REFERENCES scheduling_result(id) ON DELETE RESTRICT,
  CONSTRAINT fk_detail_operation FOREIGN KEY (operation_id,work_order_id) REFERENCES operation(id,work_order_id) ON DELETE RESTRICT,
  CONSTRAINT fk_detail_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id) ON DELETE RESTRICT,
  CONSTRAINT fk_detail_worker FOREIGN KEY (worker_id) REFERENCES worker(id) ON DELETE RESTRICT,
  CONSTRAINT ck_detail_status CHECK (scheduling_status IN ('SCHEDULED','CONFLICT','UNASSIGNED')),
  CONSTRAINT ck_detail_window CHECK ((start_time IS NULL AND end_time IS NULL) OR (start_time IS NOT NULL AND end_time IS NOT NULL AND end_time>start_time)),
  CONSTRAINT ck_detail_allocation CHECK (scheduling_status<>'SCHEDULED' OR (equipment_id IS NOT NULL AND start_time IS NOT NULL AND end_time IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
