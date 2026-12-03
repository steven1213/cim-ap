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
    description               VARCHAR(512) NULL,
    version                   BIGINT       NULL,
    deleted                   TINYINT(1)   NOT NULL DEFAULT 0,
    create_time               DATETIME(6)  NULL,
    event_time                DATETIME(6)  NULL,
    create_user               VARCHAR(64)  NULL,
    event_user                VARCHAR(64)  NULL,
    event_name                VARCHAR(128) NULL,
    event_comment             VARCHAR(512) NULL,
    trx_id                    VARCHAR(64)  NULL,
    tenant_id                 VARCHAR(64)  NULL,
    equipment_code            VARCHAR(64)  NOT NULL,
    equipment_name            VARCHAR(128) NOT NULL,
    class_code                VARCHAR(32)  NULL,
    wafer_sizes               VARCHAR(64)  NULL,
    batch_min                 INT          NULL,
    batch_max                 INT          NULL,
    state_code                VARCHAR(16)  NOT NULL,
    state                     VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    mds_version               BIGINT       NOT NULL DEFAULT 0,
    synced_at                 DATETIME(6)  NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE UNIQUE INDEX uk_mes_equipment_code ON mes_equipment (equipment_code, deleted);
CREATE INDEX idx_mes_equipment_state ON mes_equipment (state_code);

CREATE TABLE mes_equipment_state_hist (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512) NULL,
    version                   BIGINT       NULL,
    deleted                   TINYINT(1)   NOT NULL DEFAULT 0,
    create_time               DATETIME(6)  NULL,
    event_time                DATETIME(6)  NULL,
    create_user               VARCHAR(64)  NULL,
    event_user                VARCHAR(64)  NULL,
    event_name                VARCHAR(128) NULL,
    event_comment             VARCHAR(512) NULL,
    trx_id                    VARCHAR(64)  NULL,
    tenant_id                 VARCHAR(64)  NULL,
    equipment_code            VARCHAR(64)  NOT NULL,
    from_state                VARCHAR(16)  NOT NULL,
    to_state                  VARCHAR(16)  NOT NULL,
    reason_code               VARCHAR(64)  NULL,
    remark                    VARCHAR(255) NULL,
    source                    VARCHAR(16)  NOT NULL,
    occurred_at               DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_mes_equipment_hist_eqp (equipment_code, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
