-- ============================================================================
-- V9: 设备执行域（设备执行域设计 §2.2，P1 最小闭环）
--   * mes_equipment             设备投影（MDS mds.equipment.changed 下发；状态真相源随
--                               MES 执行事务演进，TrackIn SBY→PRD / TrackOut PRD→SBY）
--   * mes_equipment_state_hist  设备状态履历（append-only：from/to/reason/source）
-- 幂等：eventId + (EQUIPMENT, equipment_code) 业务键 + mds_version 单调门
-- 公共列口径与 V8（BaseDefData：create_time/event_time 系）一致。
-- ============================================================================

CREATE TABLE mes_equipment (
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
    equipment_code            VARCHAR(64)  NOT NULL,
    equipment_name            VARCHAR(128) NOT NULL,
    class_code                VARCHAR(32),
    wafer_sizes               VARCHAR(64),
    batch_min                 INT,
    batch_max                 INT,
    state_code                VARCHAR(16)  NOT NULL,
    state                     VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    mds_version               BIGINT       NOT NULL DEFAULT 0,
    synced_at                 TIMESTAMP,
    CONSTRAINT pk_mes_equipment PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_equipment_code ON mes_equipment (equipment_code, deleted);
CREATE INDEX idx_mes_equipment_state ON mes_equipment (state_code);

CREATE TABLE mes_equipment_state_hist (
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
    equipment_code            VARCHAR(64)  NOT NULL,
    from_state                VARCHAR(16)  NOT NULL,
    to_state                  VARCHAR(16)  NOT NULL,
    reason_code               VARCHAR(64),
    remark                    VARCHAR(255),
    source                    VARCHAR(16)  NOT NULL,
    occurred_at               TIMESTAMP    NOT NULL,
    CONSTRAINT pk_mes_equipment_state_hist PRIMARY KEY (id)
);
CREATE INDEX idx_mes_equipment_hist_eqp ON mes_equipment_state_hist (equipment_code, occurred_at);
