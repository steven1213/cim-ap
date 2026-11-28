-- MDS WIP 规则域 V41（2026-11-28，WIP 全量闭环对标评审 P1 第二批两件）
-- 设计口径（docs/business/mds-ap/server/mds-wip-gap-review.md §5 V41）：
--   * cim_equipment_qual（设备资格矩阵）：capability=静态能跑（{capabilityCode,waferSize}，
--     V7/V35），qual=时效性许可，两表并存各司其职。维度 equipment_id × recipe_ref? ×
--     product_id?（两者可空=设备级通用资格）× 生效期 from/to；qual_state
--     QUALIFIED/EXPIRED/SUSPENDED；过期动作 expire_action LOCK（锁机）/WARN（仅提示）。
--     过期判定不落库改状态（无定时器依赖）：运行时 GET /equipment-quals/check 按
--     now() 实时计算，MES 开批/派工前调用，EXPIRED 即按 expire_action 处置。
--   * cim_sampling_plan（GAP-08 抽检计划）：level LOT/WAFER/WAFER_SET；频率三类
--     EVERY_N_LOTS（每 N 批）/ BY_EQUIP（按机台各计频）/ BY_INTERVAL（间隔分钟）；
--     抽片规则 FIXED/RANDOM/FIRST_LAST/BY_SLOT + pick_value（随机比例/首尾片数/槽位）
--     ；绑定 inspection_std_id（V33 检验标准）与 edc_param_set_id（V28 参数集）均可空
--     ；tighten_on_fail 失败动态加严开关。执行计数与触发归 MES，MDS 只存口径。
--   * 两表均带编辑锁三列，锁类型 equipQual/samplingPlan 登记进
--     LocationLockController.EDIT_PERM 与 EditLockSupport.TABLES（加域第 6+7 处）。

-- ---------------------------------------------------------------- 设备资格矩阵（P1-4）
CREATE TABLE cim_equipment_qual (
    id               VARCHAR(64)   NOT NULL,
    description      VARCHAR(512),
    version          BIGINT,
    deleted          BOOLEAN       NOT NULL DEFAULT FALSE,
    create_time      TIMESTAMP,
    event_time       TIMESTAMP,
    create_user      VARCHAR(64),
    event_user       VARCHAR(64),
    event_name       VARCHAR(128),
    event_comment    VARCHAR(512),
    trx_id           VARCHAR(64),
    tenant_id        VARCHAR(64),
    is_occupied      BOOLEAN       NOT NULL DEFAULT FALSE,
    occupied_by      VARCHAR(64)   NULL,
    occupied_at      TIMESTAMP     NULL,
    equipment_id     VARCHAR(64)   NOT NULL,
    recipe_ref       VARCHAR(128)  NULL,
    product_id       VARCHAR(64)   NULL,
    qual_state       VARCHAR(16)   NOT NULL DEFAULT 'QUALIFIED',
    effective_from   TIMESTAMP     NOT NULL,
    effective_to     TIMESTAMP     NOT NULL,
    expire_action    VARCHAR(16)   NOT NULL DEFAULT 'LOCK',
    is_enabled       BOOLEAN       NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_cim_equipment_qual PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_cim_eqp_qual ON cim_equipment_qual (equipment_id, recipe_ref, product_id, deleted);
CREATE INDEX idx_cim_eqp_qual_eqp ON cim_equipment_qual (equipment_id, deleted, is_enabled);
CREATE INDEX idx_cim_eqp_qual_to ON cim_equipment_qual (effective_to, deleted);

-- ---------------------------------------------------------------- 抽检计划（GAP-08）
CREATE TABLE cim_sampling_plan (
    id                 VARCHAR(64)  NOT NULL,
    description        VARCHAR(512),
    version            BIGINT,
    deleted            BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time        TIMESTAMP,
    event_time         TIMESTAMP,
    create_user        VARCHAR(64),
    event_user         VARCHAR(64),
    event_name         VARCHAR(128),
    event_comment      VARCHAR(512),
    trx_id             VARCHAR(64),
    tenant_id          VARCHAR(64),
    is_occupied        BOOLEAN      NOT NULL DEFAULT FALSE,
    occupied_by        VARCHAR(64)  NULL,
    occupied_at        TIMESTAMP    NULL,
    plan_code          VARCHAR(32)  NOT NULL,
    plan_name          VARCHAR(128) NOT NULL,
    level              VARCHAR(16)  NOT NULL DEFAULT 'LOT',
    frequency_type     VARCHAR(16)  NOT NULL DEFAULT 'EVERY_N_LOTS',
    frequency_value    INT          NULL,
    pick_rule          VARCHAR(16)  NOT NULL DEFAULT 'FIXED',
    pick_value         INT          NULL,
    inspection_std_id  VARCHAR(64)  NULL,
    edc_param_set_id   VARCHAR(64)  NULL,
    tighten_on_fail    BOOLEAN      NOT NULL DEFAULT FALSE,
    is_enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_cim_sampling_plan PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_cim_sampling_plan ON cim_sampling_plan (plan_code, deleted);
CREATE INDEX idx_cim_sampling_plan_std ON cim_sampling_plan (inspection_std_id, deleted);
