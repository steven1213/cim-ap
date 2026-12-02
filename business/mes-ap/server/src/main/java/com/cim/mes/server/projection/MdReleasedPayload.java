package com.cim.mes.server.projection;

/**
 * MDS 发布载荷——跨 AP 集成事件 {@code MD_RELEASED} 的 JSON body。
 *
 * <p><b>刻意只含执行态投影所需字段</b>：完整建模对象（flow_xml / 配方 body / ECN 全文）
 * 不进事件载荷，也不落 MES 库；确需查看时回 MDS。
 * 设计依据：docs/business/mes-ap/server/mds-mes-integration-design.md §3.2。</p>
 *
 * @param releaseId  批次锚点，与 entityId 拼成幂等键
 * @param domain     域编码（FLOW / RECIPE / EQUIPMENT ...）
 * @param siteCode   订阅范围（Site 是业务主数据，见 multi-site §0.3）
 * @param entityId   MDS 侧主键
 * @param entityCode 业务编码（如 flow_code）
 * @param mdsVersion MDS 实体 @Version，消费侧按此做单调校验（防乱序回退）
 * @param state      域状态（ACTIVE / FROZEN / DISABLED）
 * @param name       展示名
 * @param payloadRef 大载荷外置引用，可空；MES 只存引用不解析内容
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
