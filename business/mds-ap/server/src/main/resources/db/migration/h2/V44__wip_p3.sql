-- MDS WIP P3 V44（2026-11-30，WIP 全量闭环收官轮：Reticle 库位语义 + Wafer Map 模板最小集）
-- 设计口径（docs/business/mds-ap/server/mds-wip-gap-review.md §5 收官条目 11/12）：
--   * cim_reticle 补库位语义两列：shelf（架位号）/ slot（槽位号）——存放库
--     home_equipment_id 已有（V32 MATERIAL 大类存储设备），缺「库内位置」粒度；
--     AMHS 运行域按 库(equipment)+架(shelf)+槽(slot) 三段定位光罩盒，
--     主数据只存台账位置，实时位移归 MCS/运行域。
--   * 新建 cim_wafer_map_template：Wafer Map 模板最小集（SEMI E142/E85 口径裁剪，
--     6 寸厂够用为度）——模板编码/名称 + 晶圆尺寸 + die 网格（行×列）+
--     die 尺寸（μm，可空）+ 边缘方向（NOTCH/FLAT）+ die 原点四角（可空）。
--     映射数据本体（gooddie 位图/测试数据归档）归运行域，主数据只管「模板怎么画格子」。
--   * mds.sorter_job_type 字典（GAP-04，八类 Sorter Job）走 MdsDictSeedService
--     （Java 种子，非本脚本）；Sorter 自动化后置，仅字典备案不建域表。

-- ---------------------------------------------------------------- 光罩库位语义（评审 D4②）
ALTER TABLE cim_reticle ADD COLUMN shelf VARCHAR(64) NULL;
ALTER TABLE cim_reticle ADD COLUMN slot  VARCHAR(32) NULL;

-- ---------------------------------------------------------------- Wafer Map 模板最小集（评审 D1②）
-- grid_rows/grid_cols 刻意不用 rows/cols（SQL 标准保留词，H2/MySQL 双方言兼容）
CREATE TABLE cim_wafer_map_template (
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
    template_code    VARCHAR(64)   NOT NULL,
    template_name    VARCHAR(128)  NOT NULL,
    wafer_size       VARCHAR(16),
    grid_rows        INT           NOT NULL,
    grid_cols        INT           NOT NULL,
    die_width_um     INT,
    die_height_um    INT,
    notch_or_flat    VARCHAR(16),
    die_origin       VARCHAR(16),
    is_enabled       BOOLEAN       NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_cim_wafer_map_template PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_cim_wafer_map_template ON cim_wafer_map_template (template_code, deleted);
CREATE INDEX idx_cim_wafer_map_size ON cim_wafer_map_template (wafer_size, deleted);
