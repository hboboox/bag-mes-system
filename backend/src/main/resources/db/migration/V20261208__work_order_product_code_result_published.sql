-- 已按旧版 01~04 建好的 MySQL 库升级用（新库直接执行 01~04 即可，不需要本文件）。只执行一次。
-- 不在 spring.sql.init 中自动执行。
ALTER TABLE work_order
  ADD COLUMN product_code VARCHAR(50) NULL COMMENT '产品编码（关联 mes_bom.parent_code）' AFTER product_name,
  ADD KEY idx_order_product (product_code);
ALTER TABLE scheduling_result
  DROP CHECK ck_result_status,
  ADD CONSTRAINT ck_result_status CHECK (scheduling_status IN ('DRAFT','FEASIBLE','INFEASIBLE','PUBLISHED'));
ALTER TABLE work_dispatch
  DROP INDEX idx_dispatch_detail,
  ADD UNIQUE KEY uk_dispatch_detail (scheduling_result_detail_id);
UPDATE work_order SET product_code='F-001' WHERE order_no='DEMO-BAG-001' AND product_code IS NULL;
