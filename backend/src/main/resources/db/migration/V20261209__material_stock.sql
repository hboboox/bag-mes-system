-- 已按旧版 01~04 建好的 MySQL 库升级用：新增物料库存台账表 mes_material_stock（新库执行 02 即已包含）。
-- 可重复执行（IF NOT EXISTS）；不在 spring.sql.init 中自动执行。
CREATE TABLE IF NOT EXISTS mes_material_stock (
    id            BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    material_code VARCHAR(32)    NOT NULL COMMENT '物料编码 → mes_material.material_code',
    stock_qty     DECIMAL(15,3)  NOT NULL DEFAULT 0 COMMENT '当前可用库存（基本计量单位）',
    last_change   DECIMAL(15,3)  NULL     COMMENT '最近一次变动量（入库为正，盘点调整为差值）',
    last_remark   VARCHAR(255)   NULL     COMMENT '最近一次变动说明：采购入库单号、盘点原因等',
    create_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    CONSTRAINT uk_stock_material UNIQUE (material_code),
    CONSTRAINT fk_stock_material FOREIGN KEY (material_code) REFERENCES mes_material (material_code) ON DELETE CASCADE,
    CONSTRAINT ck_stock_qty CHECK (stock_qty >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物料库存台账';
