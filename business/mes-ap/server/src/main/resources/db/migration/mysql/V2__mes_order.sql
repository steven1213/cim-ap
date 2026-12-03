-- MES V2（MySQL，生产订单 / 工单 / ERP 防腐层）——与 h2/V2 成对，方言差异仅列类型
-- 设计依据：docs/business/mes-ap/server/product-order-work-order-design.md §3

CREATE TABLE mes_product_order (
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
    due_at           DATETIME(3),
    planned_start_at DATETIME(3),
    status           VARCHAR(32)  NOT NULL,
    hold_reason      VARCHAR(64),
    cancel_reason    VARCHAR(64),
    remark           VARCHAR(512),
    qty_assigned     DECIMAL(18,4) NOT NULL DEFAULT 0,
    qty_completed    DECIMAL(18,4) NOT NULL DEFAULT 0,
    qty_scrapped     DECIMAL(18,4) NOT NULL DEFAULT 0,
    confirmed_at     DATETIME(3),
    closed_at        DATETIME(3),
    source_payload_ref VARCHAR(256),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE UNIQUE INDEX uk_mes_product_order_no ON mes_product_order (order_no, deleted);
CREATE UNIQUE INDEX uk_mes_product_order_ext ON mes_product_order
    (source, external_system, external_order_no, external_line_no, deleted);
CREATE INDEX idx_mes_product_order_list ON mes_product_order (status, site_code, deleted);

CREATE TABLE mes_work_order (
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
    scheduled_start_at DATETIME(3),
    scheduled_end_at DATETIME(3),
    released_at      DATETIME(3),
    completed_at     DATETIME(3),
    hold_reason      VARCHAR(64),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE UNIQUE INDEX uk_mes_work_order_no ON mes_work_order (work_order_no, deleted);
CREATE INDEX idx_mes_work_order_order ON mes_work_order (product_order_id, deleted);

CREATE TABLE mes_erp_code_mapping (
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
    mapping_type     VARCHAR(32)  NOT NULL,
    external_system  VARCHAR(64)  NOT NULL,
    external_code    VARCHAR(128) NOT NULL,
    internal_code    VARCHAR(128) NOT NULL,
    site_code        VARCHAR(64),
    enabled          TINYINT(1)   NOT NULL DEFAULT 1,
    valid_from       DATETIME(3),
    valid_to         DATETIME(3),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
-- site_code 必须进唯一键：同一外部编码允许「通用映射 + 站点覆盖」共存，
-- 翻译器按站点优先命中；漏掉会让站点覆盖无法落库。
CREATE UNIQUE INDEX uk_mes_erp_mapping_key ON mes_erp_code_mapping
    (external_system, mapping_type, external_code, site_code, deleted);

CREATE TABLE mes_order_inbox (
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
    resolved_at      DATETIME(3),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE UNIQUE INDEX uk_mes_order_inbox_key ON mes_order_inbox
    (source_system, external_order_no, external_line_no, external_version, deleted);
CREATE INDEX idx_mes_order_inbox_status ON mes_order_inbox (status, deleted);
