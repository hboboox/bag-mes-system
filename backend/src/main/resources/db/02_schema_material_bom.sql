-- =============================================================
-- 02 物料主数据 + BOM（字段名严格对齐《箱包BOM与物料主数据模板.xlsx》「MES导入字段对照」Sheet）
--    以及系统审计表 mes_operation_log（AOP 审计切面写入，系统监控模块展示）
-- 数据（67 条物料 + 41 条 BOM）在 04_data_seed.sql 中
-- 与 01 保持同一风格：CREATE TABLE IF NOT EXISTS、无 DROP；重建请删库后按 01~04 重新执行
-- 同一脚本也由 H2（MODE=MySQL）在自动化测试中执行，只使用两者都支持的语法
-- =============================================================

-- ---------------------------------------------------------
-- 物料主数据
-- ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS mes_material (
    id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    material_code    VARCHAR(32)   NOT NULL COMMENT '物料编码：类别码-3位流水号，唯一，停用不复用',
    material_group   VARCHAR(8)    NOT NULL COMMENT '类别码：M01~M11 / G / F，与编码前缀一致',
    group_name       VARCHAR(32)   NOT NULL COMMENT '物料类别中文名，报表按它分组',
    material_name    VARCHAR(64)   NOT NULL COMMENT '物料名称：材质+规格+用途',
    specification    VARCHAR(128)  NULL     COMMENT '规格型号：克重/厚度/幅宽/尺寸',
    base_uom         VARCHAR(8)    NOT NULL COMMENT '基本计量单位：米/个/对/套/片/kg/包/张',
    procurement_type VARCHAR(8)    NOT NULL COMMENT '供应方式：外购 / 自制',
    loss_rate        DECIMAL(6,4)  NOT NULL DEFAULT 0 COMMENT '默认损耗率，小数存储，0.08 = 8%',
    remark           VARCHAR(255)  NULL     COMMENT '备注：工艺要求、替代料、危化品提示等',
    create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    CONSTRAINT uk_material_code UNIQUE (material_code),
    CONSTRAINT ck_material_procurement CHECK (procurement_type IN ('外购', '自制')),
    CONSTRAINT ck_material_loss_rate CHECK (loss_rate >= 0 AND loss_rate < 1),
    KEY idx_material_group (material_group)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物料主数据';

-- ---------------------------------------------------------
-- BOM 清单（示例产品 F-001 城市通勤双肩包20L）
-- 层级：0=成品根节点（parent_code 为空），1=总装直接件，2=部件下物料
-- ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS mes_bom (
    id             BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    bom_level      INT            NOT NULL COMMENT '层级：0=成品，1=总装直接件，2=部件下物料',
    parent_code    VARCHAR(32)    NULL     COMMENT '父件编码，根节点留空',
    component_code VARCHAR(32)    NOT NULL COMMENT '子件编码，必须存在于物料主数据',
    qty_per        DECIMAL(12,4)  NOT NULL COMMENT '单位用量：生产 1 个父件所需子件数量（基本单位）',
    loss_rate      DECIMAL(6,4)   NOT NULL DEFAULT 0 COMMENT '损耗率，小数存储，可与主数据默认值不同',
    qty_with_loss  DECIMAL(12,3)  NOT NULL COMMENT '含损耗用量 = ROUND(qty_per*(1+loss_rate),3)',
    operation      VARCHAR(16)    NULL     COMMENT '装配工序：裁料 / 车缝 / 总装 / 包装',
    remark         VARCHAR(255)   NULL     COMMENT '备注：替代料说明、特殊工艺要求',
    create_time    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    CONSTRAINT uk_bom_parent_component UNIQUE (parent_code, component_code),
    CONSTRAINT fk_bom_component FOREIGN KEY (component_code) REFERENCES mes_material (material_code),
    CONSTRAINT fk_bom_parent FOREIGN KEY (parent_code) REFERENCES mes_material (material_code),
    CONSTRAINT ck_bom_level CHECK (bom_level >= 0),
    CONSTRAINT ck_bom_qty CHECK (qty_per > 0),
    KEY idx_bom_parent (parent_code),
    KEY idx_bom_component (component_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'BOM清单';

-- ---------------------------------------------------------
-- 物料库存台账（2026-12-09 新增）：每个物料一行当前可用库存，齐套校验默认读取它。
-- 单独建表而不是给 mes_material 加列，保证 mes_material 字段仍严格对齐模板「MES导入字段对照」。
-- 旧库升级见 db/migration/V20261209__material_stock.sql
-- ---------------------------------------------------------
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

-- ---------------------------------------------------------
-- 系统表：接口操作日志（不计入 21 张业务表）；trace_id 为 2026-12-08 新增，旧库升级见 db/migration
-- ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS mes_operation_log (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    http_method  VARCHAR(10)   NOT NULL COMMENT 'HTTP 方法',
    request_uri  VARCHAR(255)  NOT NULL COMMENT '接口路径',
    handler      VARCHAR(255)  NULL     COMMENT '处理方法：类名#方法名',
    request_args TEXT          NULL     COMMENT '请求参数（截断至 2000 字符）',
    success      TINYINT(1)    NOT NULL COMMENT '结果状态：1 成功 0 失败',
    result_code  INT           NULL     COMMENT 'Result.code',
    error_msg    VARCHAR(500)  NULL     COMMENT '失败原因',
    cost_ms      BIGINT        NOT NULL COMMENT '耗时（毫秒）',
    client_ip    VARCHAR(64)   NULL     COMMENT '客户端 IP',
    trace_id     VARCHAR(64)   NULL     COMMENT '链路追踪号（AccessLogFilter 生成，响应头 X-Trace-Id）',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
    PRIMARY KEY (id),
    KEY idx_oplog_time (create_time),
    KEY idx_oplog_trace (trace_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '接口操作日志';
