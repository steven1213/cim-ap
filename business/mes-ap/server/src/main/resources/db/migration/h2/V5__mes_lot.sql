-- MES V5（H2）：批次（Lot）与批次履历；工单补 qty_lot_assigned 作为批次占用守门账
-- ⚠️ V1–V4 已应用不可改；本迁移只 ADD COLUMN + 新表。
-- ⚠️ 列定义须与实体 @Column 精确对齐（ddl-auto=validate）。

ALTER TABLE mes_work_order ADD COLUMN qty_lot_assigned DECIMAL(18,4) NOT NULL DEFAULT 0;

CREATE TABLE mes_lot (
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
    lot_no               VARCHAR(64)  NOT NULL,
    lot_type             VARCHAR(32)  NOT NULL,
    work_order_id        VARCHAR(64)  NOT NULL,
    work_order_no        VARCHAR(64)  NOT NULL,
    product_order_no     VARCHAR(64)  NOT NULL,
    product_code         VARCHAR(64)  NOT NULL,
    product_version      VARCHAR(32),
    flow_code            VARCHAR(64)  NOT NULL,
    flow_version         BIGINT,
    current_operation_code VARCHAR(64),
    qty                  DECIMAL(18,4) NOT NULL,
    uom                  VARCHAR(16)  NOT NULL,
    qty_completed        DECIMAL(18,4) NOT NULL DEFAULT 0,
    qty_scrapped         DECIMAL(18,4) NOT NULL DEFAULT 0,
    carrier_id           VARCHAR(64),
    slot_count           INT,
    status               VARCHAR(32)  NOT NULL,
    hold_reason          VARCHAR(64),
    cancel_reason        VARCHAR(64),
    quality_result       VARCHAR(32),
    parent_lot_id        VARCHAR(64),
    genealogy_root_id    VARCHAR(64),
    incoming_lot_no      VARCHAR(64),
    material_lot_no      VARCHAR(64),
    scheduled_start_at   TIMESTAMP,
    scheduled_end_at     TIMESTAMP,
    released_at          TIMESTAMP,
    completed_at         TIMESTAMP,
    cancelled_at         TIMESTAMP,
    remark               VARCHAR(512),
    source_payload_ref   VARCHAR(256),
    CONSTRAINT pk_mes_lot PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_lot_no ON mes_lot (lot_no, deleted);
CREATE INDEX idx_mes_lot_work_order ON mes_lot (work_order_id, deleted);
CREATE INDEX idx_mes_lot_status ON mes_lot (status, deleted);

-- 履历只追加不更新：追溯链的事实源，禁止物理删除
CREATE TABLE mes_lot_event (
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
    event_no             VARCHAR(64)  NOT NULL,
    lot_no               VARCHAR(64)  NOT NULL,
    event_type           VARCHAR(32)  NOT NULL,
    from_status          VARCHAR(32),
    to_status            VARCHAR(32),
    qty_delta            DECIMAL(18,4) NOT NULL DEFAULT 0,
    reason_code          VARCHAR(64),
    operator_id          VARCHAR(64),
    occurred_at          TIMESTAMP    NOT NULL,
    trace_id             VARCHAR(64),
    payload_ref          VARCHAR(256),
    CONSTRAINT pk_mes_lot_event PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_lot_event_no ON mes_lot_event (event_no, deleted);
CREATE INDEX idx_mes_lot_event_lot ON mes_lot_event (lot_no, occurred_at);
