-- MES V1（MySQL，执行态投影表）——与 h2/V1 成对，方言差异仅列类型
-- 设计依据：docs/business/mes-ap/server/mds-mes-integration-design.md §4
-- ⚠️ 不是 MDS 建模表复制；只存派工必需字段 + 版本锚点 + 幂等键。

CREATE TABLE mes_md_projection (
    id               VARCHAR(64)  NOT NULL,
    description      VARCHAR(512),
    version          BIGINT,
    deleted          TINYINT(1)   NOT NULL DEFAULT 0,
    create_time      DATETIME(3),
    event_time       DATETIME(3),
    create_user      VARCHAR(64),
    event_user       VARCHAR(64),
    event_name       VARCHAR(128),
    event_comment    VARCHAR(512),
    trx_id           VARCHAR(64),
    tenant_id        VARCHAR(64),
    release_id       VARCHAR(64)  NOT NULL,
    entity_id        VARCHAR(64)  NOT NULL,
    entity_code      VARCHAR(64),
    domain           VARCHAR(32)  NOT NULL,
    site_code        VARCHAR(64),
    state            VARCHAR(32),
    name             VARCHAR(128),
    mds_version      BIGINT       NOT NULL,
    payload_ref      VARCHAR(256),
    synced_at        DATETIME(3),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE UNIQUE INDEX uk_mes_md_projection_key ON mes_md_projection (domain, entity_id, deleted);
CREATE INDEX idx_mes_md_projection_lookup ON mes_md_projection (domain, site_code, entity_code, deleted);
