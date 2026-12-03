-- =====================================================================
-- V45 载具域重写：逐台台账 → 规格主数据（2026-12-03 载具管理设计 v2 §3.1）
-- 口径：规格=主数据归 MDS；逐台实例（状态/计数/绑定批次）归 MES（mes_carrier）。
--   * 旧 cim_carrier 是逐台台账（无规格层、与 MES 实例职责冲突）→ 废弃，不做兼容。
--   * cim_carrier_spec：规格层——类型/尺寸/槽数 + 三大寿命阈值
--     （清洗上限 clean_limit / 单清洗周期绑定次数上限 use_count_limit /
--      单清洗周期累计使用时长上限 usage_time_limit_minutes，可空=不按该项触发）。
--   * 阈值字段载具专属，经独立主题 mds.carrier.spec.changed 单向下发 MES 投影
--     （不复用 mds.md.released 通用主数据契约）。
--   * spec_code 参与 MES 载具号生成（{prefix}{spec_code}-{流水}），
--     全局唯一、建后不可改；带全库主数据同款编辑锁三列。
-- =====================================================================

DROP TABLE cim_carrier;

-- ---------------------------------------------------------------- 载具规格（Carrier Spec）
CREATE TABLE cim_carrier_spec (
    id                        VARCHAR(64)  NOT NULL,
    description               VARCHAR(512),
    version                   BIGINT,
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
    spec_name                 VARCHAR(128) NOT NULL,
    carrier_type              VARCHAR(32)  NULL,
    wafer_size                VARCHAR(16)  NULL,
    capacity                  INT          NULL,
    clean_limit               INT          NULL,
    use_count_limit           INT          NULL,
    usage_time_limit_minutes  INT          NULL,
    is_enabled                BOOLEAN      NOT NULL DEFAULT TRUE,
    is_occupied               BOOLEAN      NOT NULL DEFAULT FALSE,
    occupied_by               VARCHAR(64)  NULL,
    occupied_at               TIMESTAMP    NULL,
    CONSTRAINT pk_cim_carrier_spec PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE UNIQUE INDEX uk_cim_carrier_spec ON cim_carrier_spec (spec_code, deleted);
CREATE INDEX idx_cim_carrier_spec_size ON cim_carrier_spec (wafer_size);
