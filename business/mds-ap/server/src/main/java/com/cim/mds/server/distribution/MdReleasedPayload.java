package com.cim.mds.server.distribution;

/**
 * MDS 发布载荷（线缆格式）。与 MES 侧 {@code com.cim.mes.server.projection.MdReleasedPayload}
 * 字段一一对应——两侧各持自己的 DTO 是集成事件的正确形态（发布方不依赖消费方的类）。
 *
 * <p>契约见 docs/business/mes-ap/server/mds-mes-integration-design.md §3.2。</p>
 *
 * @param releaseId  批次锚点（Flow 状态动作 id，幂等溯源用）
 * @param domain     域编码（FLOW）
 * @param siteCode   站点范围；Flow 未绑站点时为空，消费侧不过滤
 * @param entityId   MDS 实体主键
 * @param entityCode 业务编码（flow_code）
 * @param mdsVersion MDS 实体 @Version（乐观锁版本）
 * @param state      状态（ACTIVE / DISABLED / FROZEN）
 * @param name       展示名
 * @param payloadRef 大载荷外置引用（flow_xml 不放事件体）
 * @param occurredAt ISO-8601 发布时间
 */
public record MdReleasedPayload(
        String releaseId,
        String domain,
        String siteCode,
        String entityId,
        String entityCode,
        long mdsVersion,
        String state,
        String name,
        String payloadRef,
        String occurredAt) {
}
