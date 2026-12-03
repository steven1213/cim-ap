-- MES V4（MySQL）：生产订单移除 site_code（Site 属于执行层，只在 WorkOrder 上维护）——与 h2/V4 成对
-- ⚠️ V2 已应用不可改；本迁移只删 PO 上的列与索引，不动 WorkOrder / ACL 映射的 site_code。

DROP INDEX idx_mes_product_order_list ON mes_product_order;
ALTER TABLE mes_product_order DROP COLUMN site_code;
CREATE INDEX idx_mes_product_order_list ON mes_product_order (status, deleted);
