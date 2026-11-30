-- MDS WIP 规则域 V42（2026-11-28，WIP 全量闭环对标评审 P2 横向扩展四件）
-- 设计口径（docs/business/mds-ap/server/mds-wip-gap-review.md §5 V42）：
--   * 物料域扩口径：cim_consumable.material_kind 值域扩 CHEMICAL/GAS/TARGET
--     （列不变，值域守门在 ConsumableAdminService.checkKind；CHEMICAL/GAS/TARGET
--     同属可被消耗品 BOM 引用的「消耗家族」，DURABLE 仍挡 BOM）。
--   * cim_product：qty_unit_mode（WAFER/DIE，Qty 口径——按片放行还是按 die 放行，
--     避免执行层硬编码）+ pilot_qty / pilot_every_n（母批/Pilot 配对：Pilot 批片数
--     与「每 N 个生产批插一枚 Pilot 批」的插入频率，对应评审 pilot_interval 口径）。
--   * cim_flow.rework_spec_mode（INHERIT/OVERRIDE）：返工流程的规格继承口径——
--     INHERIT 沿用原流程的检验/工艺规格，OVERRIDE 由返工流程自带规格。
--   * cim_flow_qtime 增强：warn_before_min（预警提前量：剩余时长 ≤ N 分钟先告警
--     不阻断）+ tool_group_id（设备组维度变体：同 from→to 边可对特定设备组收紧/
--     放宽 max_minutes，空 = 流程默认）。唯一索引重建扩列 tool_group_id
--     （V14 uk_cim_flow_qtime 是 UNIQUE INDEX 非 CONSTRAINT——直接 DROP INDEX 重建）；
--     NULL 变体行在唯一索引下天然不冲突，应用层判重仍兜底（from->to+group 维度）。
--   * cim_material_alias：物料别名表（三套料号 ERP/VENDOR/INTERNAL）——耗材域
--     三套编码体系的映射桥（ERP 料号 / 厂商料号 / 内部料号），MES 与 ERP/采购
--     对接时按 alias_type+alias_code 反查 consumable。

-- ---------------------------------------------------------------- 产品口径扩展（物料域 + Pilot 配对）
ALTER TABLE cim_product ADD COLUMN qty_unit_mode   VARCHAR(16)  NOT NULL DEFAULT 'WAFER';
ALTER TABLE cim_product ADD COLUMN pilot_qty       INT          NULL;
ALTER TABLE cim_product ADD COLUMN pilot_every_n   INT          NULL;

-- ---------------------------------------------------------------- 返工规格继承口径
ALTER TABLE cim_flow ADD COLUMN rework_spec_mode VARCHAR(16) NOT NULL DEFAULT 'INHERIT';

-- ---------------------------------------------------------------- Q-time 增强
ALTER TABLE cim_flow_qtime ADD COLUMN warn_before_min INT          NULL;
ALTER TABLE cim_flow_qtime ADD COLUMN tool_group_id   VARCHAR(64)  NULL;
ALTER TABLE cim_flow_qtime DROP INDEX uk_cim_flow_qtime;
CREATE UNIQUE INDEX uk_cim_flow_qtime ON cim_flow_qtime (flow_id, from_node_id, to_node_id, tool_group_id, deleted);
CREATE INDEX idx_cim_flow_qtime_group ON cim_flow_qtime (tool_group_id, deleted);

-- ---------------------------------------------------------------- 物料别名（三套料号）
CREATE TABLE cim_material_alias (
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
    consumable_id    VARCHAR(64)   NOT NULL,
    alias_type       VARCHAR(16)   NOT NULL,
    alias_code       VARCHAR(64)   NOT NULL,
    CONSTRAINT pk_cim_material_alias PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_cim_material_alias ON cim_material_alias (consumable_id, alias_type, alias_code, deleted);
CREATE INDEX idx_cim_material_alias_code ON cim_material_alias (alias_code, deleted);
