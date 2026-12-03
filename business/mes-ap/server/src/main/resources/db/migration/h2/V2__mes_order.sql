-- MES V2（H2，生产订单 / 工单 / ERP 防腐层）
-- 设计依据：docs/business/mes-ap/server/product-order-work-order-design.md §3
-- ⚠️ BaseDefData / Auditable 基类列逐列对齐（ddl-auto=validate）；Flyway 号应用后不可改。

CREATE TABLE mes_product_order (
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
    order_no         VARCHAR(64)  NOT NULL,
    source           VARCHAR(16)  NOT NULL,
    external_system  VARCHAR(64),
    external_order_no VARCHAR(64),
    external_line_no VARCHAR(32),
    external_version BIGINT,
    product_code     VARCHAR(64)  NOT NULL,
    product_version  VARCHAR(32),
    site_code        VARCHAR(64),
    qty_ordered      DECIMAL(18,4) NOT NULL,
    uom              VARCHAR(16)  NOT NULL,
    priority         INT,
    due_at           TIMESTAMP,
    planned_start_at TIMESTAMP,
    status           VARCHAR(32)  NOT NULL,
    hold_reason      VARCHAR(64),
    cancel_reason    VARCHAR(64),
    remark           VARCHAR(512),
    qty_assigned     DECIMAL(18,4) NOT NULL DEFAULT 0,
    qty_completed    DECIMAL(18,4) NOT NULL DEFAULT 0,
    qty_scrapped     DECIMAL(18,4) NOT NULL DEFAULT 0,
    confirmed_at     TIMESTAMP,
    closed_at        TIMESTAMP,
    source_payload_ref VARCHAR(256),
    CONSTRAINT pk_mes_product_order PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_product_order_no ON mes_product_order (order_no, deleted);
-- ERP 业务幂等键：行号缺省 1；LOCAL 来源外部列为 NULL（H2/MySQL NULL 互不相等，不冲突）
CREATE UNIQUE INDEX uk_mes_product_order_ext ON mes_product_order
    (source, external_system, external_order_no, external_line_no, deleted);
CREATE INDEX idx_mes_product_order_list ON mes_product_order (status, site_code, deleted);

CREATE TABLE mes_work_order (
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
    work_order_no    VARCHAR(64)  NOT NULL,
    product_order_id VARCHAR(64)  NOT NULL,
    flow_code        VARCHAR(64)  NOT NULL,
    flow_version     BIGINT,
    flow_projection_id VARCHAR(64),
    site_code        VARCHAR(64),
    area_code        VARCHAR(64),
    bay_code         VARCHAR(64),
    stage_code       VARCHAR(64),
    qty_planned      DECIMAL(18,4) NOT NULL,
    qty_released     DECIMAL(18,4) NOT NULL DEFAULT 0,
    qty_completed    DECIMAL(18,4) NOT NULL DEFAULT 0,
    qty_scrapped     DECIMAL(18,4) NOT NULL DEFAULT 0,
    status           VARCHAR(32)  NOT NULL,
    scheduled_start_at TIMESTAMP,
    scheduled_end_at TIMESTAMP,
    released_at      TIMESTAMP,
    completed_at     TIMESTAMP,
    hold_reason      VARCHAR(64),
    CONSTRAINT pk_mes_work_order PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_work_order_no ON mes_work_order (work_order_no, deleted);
CREATE INDEX idx_mes_work_order_order ON mes_work_order (product_order_id, deleted);

-- ERP 编码体系与 MDS/MES 主数据的映射：可维护，不硬编码（方案 §3.3）
CREATE TABLE mes_erp_code_mapping (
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
    mapping_type     VARCHAR(32)  NOT NULL,
    external_system  VARCHAR(64)  NOT NULL,
    external_code    VARCHAR(128) NOT NULL,
    internal_code    VARCHAR(128) NOT NULL,
    site_code        VARCHAR(64),
    enabled          BOOLEAN      NOT NULL DEFAULT TRUE,
    valid_from       TIMESTAMP,
    valid_to         TIMESTAMP,
    CONSTRAINT pk_mes_erp_code_mapping PRIMARY KEY (id)
);
-- site_code 必须进唯一键：同一外部编码允许「通用映射 + 站点覆盖」共存，
-- 翻译器按站点优先命中；漏掉会让站点覆盖无法落库。
CREATE UNIQUE INDEX uk_mes_erp_mapping_key ON mes_erp_code_mapping
    (external_system, mapping_type, external_code, site_code, deleted);

-- 翻译失败 / 业务冲突待办：坏消息不丢、不无限重试、不污染领域表（方案 §3.4）
CREATE TABLE mes_order_inbox (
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
    case_no          VARCHAR(64)  NOT NULL,
    source_system    VARCHAR(64)  NOT NULL,
    external_order_no VARCHAR(64) NOT NULL,
    external_line_no VARCHAR(32)  NOT NULL,
    external_version BIGINT       NOT NULL,
    event_id         VARCHAR(64),
    raw_payload      VARCHAR(4000),
    error_code       VARCHAR(64),
    error_message    VARCHAR(512),
    status           VARCHAR(32)  NOT NULL,
    retry_count      INT          NOT NULL DEFAULT 0,
    resolved_by      VARCHAR(64),
    resolved_at      TIMESTAMP,
    CONSTRAINT pk_mes_order_inbox PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_mes_order_inbox_key ON mes_order_inbox
    (source_system, external_order_no, external_line_no, external_version, deleted);
CREATE INDEX idx_mes_order_inbox_status ON mes_order_inbox (status, deleted);
