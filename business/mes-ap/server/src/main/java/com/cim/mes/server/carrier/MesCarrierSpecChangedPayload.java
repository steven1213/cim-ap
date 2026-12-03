package com.cim.mes.server.carrier;

/**
 * MDS 载具规格变更载荷——跨 AP 集成事件 {@code mds.carrier.spec.changed} 的 JSON body
 * （载具管理设计 v2 §3.2；独立主题不复用 mds.md.released——阈值字段载具专属）。
 *
 * <p>MES 侧自持契约副本（禁跨 AP 直引发布方类），字段与 MDS
 * {@code CarrierSpecEventPublisher.CarrierSpecPayload} 对齐。</p>
 *
 * @param eventId               事件唯一号（框架层 eventId 幂等）
 * @param specCode              规格码（业务幂等键 (CARRIER_SPEC, spec_code)）
 * @param specName              规格名
 * @param carrierType           载具类型
 * @param waferSize             适用晶圆尺寸
 * @param capacity              额定槽数
 * @param cleanLimit            清洗上限（可空 = 不限制）
 * @param useCountLimit         单清洗周期绑定次数上限（可空 = 不按次数触发）
 * @param usageTimeLimitMinutes 单清洗周期累计使用时长上限分钟（可空 = 不按时长触发）
 * @param version               MDS 实体版本锚点（单调门防乱序回退）
 * @param state                 ACTIVE / DISABLED
 * @param tenantId              租户（部署隔离）
 */
public record MesCarrierSpecChangedPayload(
        String eventId,
        String specCode,
        String specName,
        String carrierType,
        String waferSize,
        Integer capacity,
        Integer cleanLimit,
        Integer useCountLimit,
        Integer usageTimeLimitMinutes,
        long version,
        String state,
        String tenantId) {
}
