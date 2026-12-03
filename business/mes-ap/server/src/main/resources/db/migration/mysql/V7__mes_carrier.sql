-- =====================================================================
-- MES V7（MySQL）：载具域——规格投影 + 逐台实例 + 履历（2026-12-03 载具管理设计 v2 §3.3-§3.5）
-- 口径：
--   * 规格层归 MDS（cim_carrier_spec），经独立主题 mds.carrier.spec.changed 单向投影到
--     mes_carrier_spec（最小视图：展示/绑定校验/阈值实时值，无快照列——阈值随事件更新立即生效）。
--   * 逐台实例 mes_carrier 是载具生命周期<b>唯一权威</b>：编号一物一码、状态机、
--     计数轴（累计清洗次数 / 本周期绑定次数 / 本周期累计使用时长）。
--   * mes_carrier_event 履历只追加不更新不删除（对齐 mes-order-domain-rule）。
-- ⚠️ 列定义须与实体 @Column 精确对齐（ddl-auto=validate）。
-- =====================================================================

-- ---------------------------------------------------------------- 载具规格投影（MDS → MES 单向）
CREATE TABLE mes_carrier_spec (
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
    spec_code                 VARCHAR(32)  NOT NULL,
    spec_name                 VARCHAR(128) NULL,
    carrier_type              VARCHAR(32)  NULL,
    wafer_size                VARCHAR(16)  NULL,
    capacity                  INT          NULL,
    clean_limit               INT          NULL,
    use_count_limit           INT          NULL,
    usage_time_limit_minutes  INT          NULL,
    state                     VARCHAR(32)  NULL,
    mds_version               BIGINT       NOT NULL,
    synced_at                 TIMESTAMP    NULL,
    CONSTRAINT pk_mes_carrier_spec PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE UNIQUE INDEX uk_mes_carrier_spec ON mes_carrier_spec (spec_code, deleted);
CREATE INDEX idx_mes_carrier_spec_state ON mes_carrier_spec (state, deleted);

-- ---------------------------------------------------------------- 载具实例（生命周期唯一权威）
CREATE TABLE mes_carrier (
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
    carrier_no                VARCHAR(64)  NOT NULL,
    spec_code                 VARCHAR(32)  NOT NULL,
    status                    VARCHAR(32)  NOT NULL,
    clean_count               INT          NOT NULL DEFAULT 0,
    use_count                 INT          NOT NULL DEFAULT 0,
    usage_minutes             INT          NOT NULL DEFAULT 0,
    current_lot_no            VARCHAR(64)  NULL,
    bound_at                  TIMESTAMP    NULL,
    hold_reason               VARCHAR(255) NULL,
    scrapped_reason           VARCHAR(255) NULL,
    last_cleaned_at           TIMESTAMP    NULL,
    first_use_at              TIMESTAMP    NULL,
    CONSTRAINT pk_mes_carrier PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE UNIQUE INDEX uk_mes_carrier_no ON mes_carrier (carrier_no, deleted);
CREATE INDEX idx_mes_carrier_spec ON mes_carrier (spec_code, deleted);
CREATE INDEX idx_mes_carrier_status ON mes_carrier (status, deleted);
CREATE INDEX idx_mes_carrier_lot ON mes_carrier (current_lot_no);

-- ---------------------------------------------------------------- 载具履历（只追加）
CREATE TABLE mes_carrier_event (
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
    carrier_no                VARCHAR(64)  NOT NULL,
    event_type                VARCHAR(32)  NOT NULL,
    lot_no                    VARCHAR(64)  NULL,
    before_status             VARCHAR(32)  NULL,
    after_status              VARCHAR(32)  NULL,
    detail                    VARCHAR(1024) NULL,
    occurred_at               TIMESTAMP    NULL,
    CONSTRAINT pk_mes_carrier_event PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE INDEX idx_mes_carrier_event_no ON mes_carrier_event (carrier_no);
