-- MES V1（H2，执行态投影表）
-- 设计依据：docs/business/mes-ap/server/mds-mes-integration-design.md §4
-- ⚠️ 本表不是 MDS 建模表的复制：只存派工必需字段 + 版本锚点 + 幂等键。
--    flow_xml / 配方正文 / ECN 全文 / 历史版本一律不落 MES（建模态留 MDS）。

CREATE TABLE mes_md_projection (
    -- BaseDefData / Auditable 基类列（ddl-auto=validate 必须逐列对齐）
    id               VARCHAR(64)  NOT NULL,
    description      VARCHAR(512),
    version          BIGINT,
    deleted          BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time      TIMESTAMP,
    event_time       TIMESTAMP,
    create_user      VARCHAR(64),
    event_user       VARCHAR(64),
    event_name       VARCHAR(128),
    event_comment    VARCHAR(512),
    trx_id           VARCHAR(64),
    tenant_id        VARCHAR(64),
    -- 投影字段
    release_id       VARCHAR(64)  NOT NULL,
    entity_id        VARCHAR(64)  NOT NULL,
    entity_code      VARCHAR(64),
    domain           VARCHAR(32)  NOT NULL,
    site_code        VARCHAR(64),
    state            VARCHAR(32),
    name             VARCHAR(128),
    mds_version      BIGINT       NOT NULL,
    payload_ref      VARCHAR(256),
    synced_at        TIMESTAMP,
    CONSTRAINT pk_mes_md_projection PRIMARY KEY (id)
);
-- 幂等键：同一 MDS 实体只保留一行当前态投影（软删后可重建）
CREATE UNIQUE INDEX uk_mes_md_projection_key ON mes_md_projection (domain, entity_id, deleted);
-- 派工热路径按域 + 站点 + 编码查
CREATE INDEX idx_mes_md_projection_lookup ON mes_md_projection (domain, site_code, entity_code, deleted);
