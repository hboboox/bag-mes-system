-- =============================================================
-- 箱包 MES 数据库结构（MySQL 8.x，字符集 utf8mb4）
-- 字段名严格对齐《箱包BOM与物料主数据模板.xlsx》「MES导入字段对照」Sheet
-- 同一脚本在测试中由 H2（MODE=MySQL）执行，因此只使用两者都支持的语法
-- 用法：CREATE DATABASE bag_mes DEFAULT CHARACTER SET utf8mb4;
--       mysql -uroot -p bag_mes < schema.sql && mysql -uroot -p bag_mes < data.sql
-- =============================================================

DROP TABLE IF EXISTS mes_bom;
DROP TABLE IF EXISTS mes_material;
DROP TABLE IF EXISTS mes_operation_log;

-- ---------------------------------------------------------
-- 物料主数据（67 条初始数据）
-- ---------------------------------------------------------
CREATE TABLE mes_material (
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
    CONSTRAINT ck_material_loss_rate CHECK (loss_rate >= 0 AND loss_rate < 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物料主数据';

CREATE INDEX idx_material_group ON mes_material (material_group);

-- ---------------------------------------------------------
-- BOM 清单（41 条初始数据，示例产品 F-001 城市通勤双肩包20L）
-- 层级：0=成品根节点（parent_code 为空），1=总装直接件，2=部件下物料
-- ---------------------------------------------------------
CREATE TABLE mes_bom (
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
    CONSTRAINT ck_bom_qty CHECK (qty_per > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'BOM清单';

CREATE INDEX idx_bom_parent ON mes_bom (parent_code);
CREATE INDEX idx_bom_component ON mes_bom (component_code);

-- ---------------------------------------------------------
-- 接口操作日志（AOP 审计切面写入，系统监控模块展示）
-- ---------------------------------------------------------
CREATE TABLE mes_operation_log (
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
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '接口操作日志';

CREATE INDEX idx_oplog_time ON mes_operation_log (create_time);
