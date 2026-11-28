-- MDS WIP 规则域 V40（2026-11-28，WIP 全量闭环对标评审 P1 三件套）
-- 设计口径（docs/business/mds-ap/server/mds-wip-gap-review.md §5）：
--   * 三张规则表都是「定义层弹药」：MDS 交付可配置规则对象，MES 执行层运行时取用，
--     不含任何执行事务（Lot/Wafer/事务史归 MES-ap，边界裁定见评审文档 §3）。
--   * cim_lot_priority（GAP-01）：派工优先级等级字典。score 越大越优先（MES/RTD
--     派工引擎的排序口径源）；is_default 全局唯一（应用层守门）= 开批缺省等级；
--     自动升级链 escalate_after_hours + escalate_to_code（目标必须存在且分值更高，
--     应用层校验；升级执行归 MES 定时器，MDS 只存规则）。
--   * cim_hold_type（GAP-05）：Hold 类型 + 作用范围 + 放行条件矩阵。type_key 七类
--     固定枚举（建后不可改，MES 按字符串引用）；scope 逗号分隔四级
--     （LOT/WAFER/CARRIER/EQUIP）；放行条件 = 放行角色集（空=任一授权者）+ 是否 MRB
--     + 是否需 OCAP 关闭。Hold 原因码直接挂 reason_code 的 HOLD 类型子树（V16 已备）。
--   * cim_batch_rule（GAP-03）：合批对齐规则，产品维一条（uk product_id）。对齐口径
--     SAME_NODE（同流程同节点）/ SAME_STEP_TYPE（同工序类型）；数量守恒开关与尾批
--     阈值（剩余 ≤ 阈值并入前批）是 MES 拆合批的判定口径源，避免执行层硬编码。
--   * 三表均带编辑锁三列（与人互斥同款），锁类型 lotPriority/holdType/batchRule
--     登记进 LocationLockController.EDIT_PERM（加域第 7 处接线）。

-- ---------------------------------------------------------------- 派工优先级等级（GAP-01）
CREATE TABLE cim_lot_priority (
    id                   VARCHAR(64)    NOT NULL,
    description          VARCHAR(512),
    version              BIGINT,
    deleted              BOOLEAN        NOT NULL DEFAULT FALSE,
    create_time          TIMESTAMP,
    event_time           TIMESTAMP,
    create_user          VARCHAR(64),
    event_user           VARCHAR(64),
    event_name           VARCHAR(128),
    event_comment        VARCHAR(512),
    trx_id               VARCHAR(64),
    tenant_id            VARCHAR(64),
    is_occupied          BOOLEAN        NOT NULL DEFAULT FALSE,
    occupied_by          VARCHAR(64)    NULL,
    occupied_at          TIMESTAMP      NULL,
    priority_code        VARCHAR(32)    NOT NULL,
    priority_name        VARCHAR(128)   NOT NULL,
    score                INT            NOT NULL DEFAULT 100,
    is_default           BOOLEAN        NOT NULL DEFAULT FALSE,
    escalate_after_hours DECIMAL(8, 2)  NULL,
    escalate_to_code     VARCHAR(32)    NULL,
    is_enabled           BOOLEAN        NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_cim_lot_priority PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_cim_lot_priority ON cim_lot_priority (priority_code, deleted);
CREATE INDEX idx_cim_lot_priority_score ON cim_lot_priority (score, deleted);

-- ---------------------------------------------------------------- Hold 类型（GAP-05）
CREATE TABLE cim_hold_type (
    id                    VARCHAR(64)   NOT NULL,
    description           VARCHAR(512),
    version               BIGINT,
    deleted               BOOLEAN       NOT NULL DEFAULT FALSE,
    create_time           TIMESTAMP,
    event_time            TIMESTAMP,
    create_user           VARCHAR(64),
    event_user            VARCHAR(64),
    event_name            VARCHAR(128),
    event_comment         VARCHAR(512),
    trx_id                VARCHAR(64),
    tenant_id             VARCHAR(64),
    is_occupied           BOOLEAN       NOT NULL DEFAULT FALSE,
    occupied_by           VARCHAR(64)   NULL,
    occupied_at           TIMESTAMP     NULL,
    type_key              VARCHAR(32)   NOT NULL,
    type_name             VARCHAR(128)  NOT NULL,
    scope                 VARCHAR(64)   NOT NULL,
    release_roles         VARCHAR(512)  NULL,
    requires_mrb          BOOLEAN       NOT NULL DEFAULT FALSE,
    requires_ocap_closed  BOOLEAN       NOT NULL DEFAULT FALSE,
    sort_no               INT           NOT NULL DEFAULT 100,
    is_enabled            BOOLEAN       NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_cim_hold_type PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_cim_hold_type ON cim_hold_type (type_key, deleted);

-- ---------------------------------------------------------------- 合批对齐规则（GAP-03）
CREATE TABLE cim_batch_rule (
    id                VARCHAR(64)   NOT NULL,
    description       VARCHAR(512),
    version           BIGINT,
    deleted           BOOLEAN       NOT NULL DEFAULT FALSE,
    create_time       TIMESTAMP,
    event_time        TIMESTAMP,
    create_user       VARCHAR(64),
    event_user        VARCHAR(64),
    event_name        VARCHAR(128),
    event_comment     VARCHAR(512),
    trx_id            VARCHAR(64),
    tenant_id         VARCHAR(64),
    is_occupied       BOOLEAN       NOT NULL DEFAULT FALSE,
    occupied_by       VARCHAR(64)   NULL,
    occupied_at       TIMESTAMP     NULL,
    rule_code         VARCHAR(32)   NOT NULL,
    product_id        VARCHAR(64)   NOT NULL,
    align_mode        VARCHAR(16)   NOT NULL DEFAULT 'SAME_NODE',
    keep_qty_balance  BOOLEAN       NOT NULL DEFAULT TRUE,
    tailend_min_qty   INT           NULL,
    is_enabled        BOOLEAN       NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_cim_batch_rule PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_cim_batch_rule_code ON cim_batch_rule (rule_code, deleted);
CREATE UNIQUE INDEX uk_cim_batch_rule_prod ON cim_batch_rule (product_id, deleted);
