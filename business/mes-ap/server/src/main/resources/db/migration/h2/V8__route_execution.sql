-- =====================================================================
-- MES V8（H2）：路线执行域——Flow 图投影 + 批次执行上下文加列 + Move 事务履历
-- （2026-12-03 路线执行设计 §2.1，行业四层模型的 MES 执行态落地）
-- 口径：
--   * mes_flow_step / mes_flow_edge 是 MDS 结构化图（主题 mds.flow.changed）的投影；
--     全版本永久保留（不随 DISABLED 删除）——在制 Lot 按自己的 (flow_code, flow_version)
--     精确取图，实现「旧批旧路线」，无需快照实例化表。
--   * mes_lot 加列是执行上下文（step_state 步内子状态 + TrackIn 三要素缓存）。
--   * mes_lot_step_hist 履历只追加不更新不删除（行业铁律：报工/过站不可物理删除）。
-- ⚠️ 列定义须与实体 @Column 精确对齐（ddl-auto=validate）。
-- =====================================================================

-- ---------------------------------------------------------------- Flow 图节点投影
CREATE TABLE mes_flow_step (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512),
    version                   BIGINT,
    deleted                   BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time               TIMESTAMP,
    event_time                TIMESTAMP,
    create_user               VARCHAR(64),
    event_user                VARCHAR(64),
    event_name                VARCHAR(128),
    event_comment             VARCHAR(512),
    trx_id                    VARCHAR(64),
    tenant_id                 VARCHAR(64),
    flow_code                 VARCHAR(64)  NOT NULL,
    flow_version              BIGINT       NOT NULL,
    step_id                   VARCHAR(64)  NOT NULL,
    step_no                   INT          NOT NULL,
    step_type                 VARCHAR(16)  NOT NULL,
    step_code                 VARCHAR(64),
    step_name                 VARCHAR(128),
    operation_code            VARCHAR(64),
    recipe_ref                VARCHAR(128),
    equip_type                VARCHAR(64),
    hold_point                BOOLEAN      NOT NULL DEFAULT FALSE,
    qtime_min                 INT,
    qtime_max                 INT,
    flow_state                VARCHAR(16),
    synced_at                 TIMESTAMP,
    CONSTRAINT pk_mes_flow_step PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_flow_step ON mes_flow_step (flow_code, flow_version, step_id, deleted);
CREATE INDEX idx_mes_flow_step_pos ON mes_flow_step (flow_code, flow_version, step_no);

-- ---------------------------------------------------------------- Flow 图边投影（P1 只收不消费）
CREATE TABLE mes_flow_edge (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512),
    version                   BIGINT,
    deleted                   BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time               TIMESTAMP,
    event_time                TIMESTAMP,
    create_user               VARCHAR(64),
    event_user                VARCHAR(64),
    event_name                VARCHAR(128),
    event_comment             VARCHAR(512),
    trx_id                    VARCHAR(64),
    tenant_id                 VARCHAR(64),
    flow_code                 VARCHAR(64)  NOT NULL,
    flow_version              BIGINT       NOT NULL,
    from_step_id              VARCHAR(64)  NOT NULL,
    to_step_id                VARCHAR(64)  NOT NULL,
    edge_type                 VARCHAR(16)  NOT NULL,
    condition_expr            VARCHAR(255),
    synced_at                 TIMESTAMP,
    CONSTRAINT pk_mes_flow_edge PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_flow_edge ON mes_flow_edge (flow_code, flow_version, from_step_id, to_step_id, edge_type, deleted);

-- ---------------------------------------------------------------- Move 事务链履历（只追加）
CREATE TABLE mes_lot_step_hist (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512),
    version                   BIGINT,
    deleted                   BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time               TIMESTAMP,
    event_time                TIMESTAMP,
    create_user               VARCHAR(64),
    event_user                VARCHAR(64),
    event_name                VARCHAR(128),
    event_comment             VARCHAR(512),
    trx_id                    VARCHAR(64),
    tenant_id                 VARCHAR(64),
    lot_id                    VARCHAR(64)  NOT NULL,
    lot_no                    VARCHAR(64)  NOT NULL,
    step_no                   INT,
    operation_code            VARCHAR(64),
    step_name                 VARCHAR(128),
    event_type                VARCHAR(16)  NOT NULL,
    eqp_id                    VARCHAR(64),
    chamber_id                VARCHAR(64),
    recipe_id                 VARCHAR(128),
    recipe_version            VARCHAR(64),
    user_id                   VARCHAR(64),
    param_json                VARCHAR(2048),
    qty_good                  DECIMAL(18,4),
    qty_scrap                 DECIMAL(18,4),
    scrap_reason              VARCHAR(255),
    occurred_at               TIMESTAMP    NOT NULL,
    CONSTRAINT pk_mes_lot_step_hist PRIMARY KEY (id)
);
CREATE INDEX idx_mes_lot_step_hist_lot ON mes_lot_step_hist (lot_no, occurred_at);

-- ---------------------------------------------------------------- mes_lot 执行上下文加列
ALTER TABLE mes_lot ADD COLUMN step_state             VARCHAR(16) NOT NULL DEFAULT 'IDLE';
ALTER TABLE mes_lot ADD COLUMN track_in_eqp_id        VARCHAR(64);
ALTER TABLE mes_lot ADD COLUMN track_in_chamber_id    VARCHAR(64);
ALTER TABLE mes_lot ADD COLUMN track_in_at            TIMESTAMP;
