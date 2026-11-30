-- =====================================================================
-- V43: 流程结构增强（Step Logical Name + 子流程上下文解析前置列）
-- 设计评审: docs/business/mds-ap/server/v43-subflow-design.md
-- A 件: 步骤逻辑名——MES 集成面稳定标识（flow 内唯一；空 = 消费侧回退 step_code）。
--       行业口径（Camstar/SmartFactory）：与画布 step_code（随重排变化）解耦的稳定标识。
-- B 件（SUBFLOW 运行时展开）不需要新列——展开是运行时解析，无落库。
-- 双方言同文（新增 UK 走 CREATE UNIQUE INDEX，无 constraint/index 歧义）。
-- =====================================================================

ALTER TABLE cim_flow_step ADD COLUMN logical_name VARCHAR(128) NULL;
CREATE UNIQUE INDEX uk_cim_flow_step_logical ON cim_flow_step (flow_id, logical_name, deleted);
