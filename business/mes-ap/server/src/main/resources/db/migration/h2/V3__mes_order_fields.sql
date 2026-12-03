-- MES V3（H2）：生产订单补充字段（订单名称 / 产品描述 / 计划完工时间）
-- ⚠️ V2 已应用不可改；本迁移只做 ADD COLUMN，不重建表、不改历史号。
-- planned_start_at 在 V2 已存在，本次改为「可独立维护」（领域服务层语义，DDL 无需变更）。
-- ⚠️ 列定义须与 ProductOrder 实体 @Column 精确对齐（ddl-auto=validate）。

ALTER TABLE mes_product_order ADD COLUMN order_name VARCHAR(128);
ALTER TABLE mes_product_order ADD COLUMN product_description VARCHAR(512);
ALTER TABLE mes_product_order ADD COLUMN planned_end_at TIMESTAMP;
