-- MES V6（H2）：Lot 单表 lot_class 化 + NPW 专属字段 + 轻量片源批次库存账
-- ⚠️ V1–V5 已应用不可改；本迁移只 ADD COLUMN / 放宽 NOT NULL / 新表。
-- ⚠️ 列定义须与实体 @Column 精确对齐（ddl-auto=validate）。

ALTER TABLE mes_lot ADD COLUMN lot_class VARCHAR(32) NOT NULL DEFAULT 'PRODUCT';
ALTER TABLE mes_lot ADD COLUMN npw_type VARCHAR(32);
ALTER TABLE mes_lot ADD COLUMN source_lot_no VARCHAR(64);
ALTER TABLE mes_lot ADD COLUMN npw_stage VARCHAR(32);
ALTER TABLE mes_lot ADD COLUMN trigger_type VARCHAR(32);
ALTER TABLE mes_lot ADD COLUMN requester VARCHAR(64);
ALTER TABLE mes_lot ADD COLUMN purpose VARCHAR(128);
ALTER TABLE mes_lot ADD COLUMN equipment_id VARCHAR(64);
ALTER TABLE mes_lot ADD COLUMN chamber_id VARCHAR(64);
ALTER TABLE mes_lot ADD COLUMN recipe_id VARCHAR(64);
ALTER TABLE mes_lot ADD COLUMN recipe_version VARCHAR(32);
ALTER TABLE mes_lot ADD COLUMN monitor_result VARCHAR(32);
ALTER TABLE mes_lot ADD COLUMN measurement_ref VARCHAR(256);
ALTER TABLE mes_lot ADD COLUMN reused_count INT NOT NULL DEFAULT 0;
ALTER TABLE mes_lot ADD COLUMN recycled_count INT NOT NULL DEFAULT 0;
ALTER TABLE mes_lot ADD COLUMN max_reuse_count INT;
ALTER TABLE mes_lot ADD COLUMN max_recycle_count INT;
ALTER TABLE mes_lot ADD COLUMN downgrade_from VARCHAR(32);
ALTER TABLE mes_lot ADD COLUMN downgrade_to VARCHAR(32);
ALTER TABLE mes_lot ADD COLUMN qty_available DECIMAL(18,4);
ALTER TABLE mes_lot ADD COLUMN in_use_at TIMESTAMP;
ALTER TABLE mes_lot ADD COLUMN recycled_at TIMESTAMP;

-- 产品批次字段对 NPW 无意义：放宽为可空（实体同步 nullable=true）
ALTER TABLE mes_lot ALTER COLUMN work_order_id DROP NOT NULL;
ALTER TABLE mes_lot ALTER COLUMN work_order_no DROP NOT NULL;
ALTER TABLE mes_lot ALTER COLUMN product_order_no DROP NOT NULL;
ALTER TABLE mes_lot ALTER COLUMN product_code DROP NOT NULL;
ALTER TABLE mes_lot ALTER COLUMN flow_code DROP NOT NULL;

CREATE INDEX idx_mes_lot_class ON mes_lot (lot_class, deleted);
CREATE INDEX idx_mes_lot_source ON mes_lot (source_lot_no, deleted);

-- 轻量 NPW 片源批次：建批扣减、取消归还的库存账；不做复用/再生循环（后续范围）
CREATE TABLE mes_npw_source_lot (
    id                   VARCHAR(64)  NOT NULL,
    description          VARCHAR(512),
    version              BIGINT,
    deleted              BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time          TIMESTAMP,
    event_time           TIMESTAMP,
    create_user          VARCHAR(64),
    event_user           VARCHAR(64),
    event_name           VARCHAR(128),
    event_comment        VARCHAR(512),
    trx_id               VARCHAR(64),
    tenant_id            VARCHAR(64),
    source_lot_no        VARCHAR(64)  NOT NULL,
    npw_type             VARCHAR(32)  NOT NULL,
    wafer_grade          VARCHAR(32),
    qty_total            DECIMAL(18,4) NOT NULL,
    qty_available        DECIMAL(18,4) NOT NULL,
    uom                  VARCHAR(16)  NOT NULL,
    bank                 VARCHAR(32)  NOT NULL,
    carrier_id           VARCHAR(64),
    slot_count           INT,
    status               VARCHAR(32)  NOT NULL,
    remark               VARCHAR(512),
    CONSTRAINT pk_mes_npw_source_lot PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_npw_source_no ON mes_npw_source_lot (source_lot_no, deleted);
CREATE INDEX idx_mes_npw_source_status ON mes_npw_source_lot (status, deleted);
