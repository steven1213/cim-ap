-- =====================================================================
-- MES V8（MySQL）：路线执行域——Flow 图投影 + 批次执行上下文加列 + Move 事务履历
-- （2026-12-03 路线执行设计 §2.1；列定义与 H2 版一致，含 NULL 显式标注）
-- =====================================================================

-- ---------------------------------------------------------------- Flow 图节点投影
CREATE TABLE mes_flow_step (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512) NULL,
    version                   BIGINT       NULL,
    deleted                   BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time               TIMESTAMP    NULL,
    event_time                TIMESTAMP    NULL,
    create_user               VARCHAR(64)  NULL,
    event_user                VARCHAR(64)  NULL,
    event_name                VARCHAR(128) NULL,
    event_comment             VARCHAR(512) NULL,
    trx_id                    VARCHAR(64)  NULL,
    tenant_id                 VARCHAR(64)  NULL,
    flow_code                 VARCHAR(64)  NOT NULL,
    flow_version              BIGINT       NOT NULL,
    step_id                   VARCHAR(64)  NOT NULL,
    step_no                   INT          NOT NULL,
    step_type                 VARCHAR(16)  NOT NULL,
    step_code                 VARCHAR(64)  NULL,
    step_name                 VARCHAR(128) NULL,
    operation_code            VARCHAR(64)  NULL,
    recipe_ref                VARCHAR(128) NULL,
    equip_type                VARCHAR(64)  NULL,
    hold_point                BOOLEAN      NOT NULL DEFAULT FALSE,
    qtime_min                 INT          NULL,
    qtime_max                 INT          NULL,
    flow_state                VARCHAR(16)  NULL,
    synced_at                 TIMESTAMP    NULL,
    CONSTRAINT pk_mes_flow_step PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_flow_step ON mes_flow_step (flow_code, flow_version, step_id, deleted);
CREATE INDEX idx_mes_flow_step_pos ON mes_flow_step (flow_code, flow_version, step_no);

-- ---------------------------------------------------------------- Flow 图边投影（P1 只收不消费）
CREATE TABLE mes_flow_edge (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512) NULL,
    version                   BIGINT       NULL,
    deleted                   BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time               TIMESTAMP    NULL,
    event_time                TIMESTAMP    NULL,
    create_user               VARCHAR(64)  NULL,
    event_user                VARCHAR(64)  NULL,
    event_name                VARCHAR(128) NULL,
    event_comment             VARCHAR(512) NULL,
    trx_id                    VARCHAR(64)  NULL,
    tenant_id                 VARCHAR(64)  NULL,
    flow_code                 VARCHAR(64)  NOT NULL,
    flow_version              BIGINT       NOT NULL,
    from_step_id              VARCHAR(64)  NOT NULL,
    to_step_id                VARCHAR(64)  NOT NULL,
    edge_type                 VARCHAR(16)  NOT NULL,
    condition_expr            VARCHAR(255) NULL,
    synced_at                 TIMESTAMP    NULL,
    CONSTRAINT pk_mes_flow_edge PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_flow_edge ON mes_flow_edge (flow_code, flow_version, from_step_id, to_step_id, edge_type, deleted);

-- ---------------------------------------------------------------- Move 事务链履历（只追加）
CREATE TABLE mes_lot_step_hist (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512) NULL,
    version                   BIGINT       NULL,
    deleted                   BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time               TIMESTAMP    NULL,
    event_time                TIMESTAMP    NULL,
    create_user               VARCHAR(64)  NULL,
    event_user                VARCHAR(64)  NULL,
    event_name                VARCHAR(128) NULL,
    event_comment             VARCHAR(512) NULL,
    trx_id                    VARCHAR(64)  NULL,
    tenant_id                 VARCHAR(64)  NULL,
    lot_id                    VARCHAR(64)  NOT NULL,
    lot_no                    VARCHAR(64)  NOT NULL,
    step_no                   INT          NULL,
    operation_code            VARCHAR(64)  NULL,
    step_name                 VARCHAR(128) NULL,
    event_type                VARCHAR(16)  NOT NULL,
    eqp_id                    VARCHAR(64)  NULL,
    chamber_id                VARCHAR(64)  NULL,
    recipe_id                 VARCHAR(128) NULL,
    recipe_version            VARCHAR(64)  NULL,
    user_id                   VARCHAR(64)  NULL,
    param_json                VARCHAR(2048) NULL,
    qty_good                  DECIMAL(18,4) NULL,
    qty_scrap                 DECIMAL(18,4) NULL,
    scrap_reason              VARCHAR(255) NULL,
    occurred_at               TIMESTAMP    NOT NULL,
    CONSTRAINT pk_mes_lot_step_hist PRIMARY KEY (id)
);
CREATE INDEX idx_mes_lot_step_hist_lot ON mes_lot_step_hist (lot_no, occurred_at);

-- ---------------------------------------------------------------- mes_lot 执行上下文加列
ALTER TABLE mes_lot ADD COLUMN step_state             VARCHAR(16) NOT NULL DEFAULT 'IDLE';
ALTER TABLE mes_lot ADD COLUMN track_in_eqp_id        VARCHAR(64) NULL;
ALTER TABLE mes_lot ADD COLUMN track_in_chamber_id    VARCHAR(64) NULL;
ALTER TABLE mes_lot ADD COLUMN track_in_at            TIMESTAMP   NULL;
