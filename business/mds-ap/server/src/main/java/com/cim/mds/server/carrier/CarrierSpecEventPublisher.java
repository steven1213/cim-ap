package com.cim.mds.server.carrier;

import com.cim.core.port.IdGenerator;
import com.cim.mq.OutboxIntegrationEventPublisher;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 载具规格发布器——规格创建/更新/停用/删除后经 outbox 下发 MES 投影（设计 v2 §3.2）。
 *
 * <p><b>独立主题 {@code mds.carrier.spec.changed}</b>：阈值字段（清洗上限/次数上限/
 * 时长上限）是载具专属，不复用 {@code mds.md.released} 通用主数据契约，避免污染。
 * 业务写与事件写同事务，经 outbox 不丢。</p>
 *
 * <p><b>MQ 未装配时 no-op</b>：用 {@link ObjectProvider#getIfAvailable()} 而非注册
 * NoOp bean——后者会挡住下游 {@code @ConditionalOnMissingBean} 的装配（已实踩的坑）。
 * 调用方必须在 {@code @Transactional} 内（outbox 发布器的硬约束）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CarrierSpecEventPublisher {

    /** MES 消费端主题一致（载具管理设计 v2 §3.2）。 */
    public static final String TOPIC = "mds.carrier.spec.changed";
    public static final String TYPE = "CARRIER_SPEC_CHANGED";
    public static final String AGGREGATE_TYPE = "CARRIER_SPEC";
    public static final String STATE_ACTIVE = "ACTIVE";
    public static final String STATE_DISABLED = "DISABLED";

    private final ObjectProvider<OutboxIntegrationEventPublisher> outboxProvider;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    /**
     * 规格变更载荷（跨域值对象：只传基本类型，不直引实体——包边界棘轮口径；
     * MES 幂等键 (CARRIER_SPEC, spec_code)）。
     */
    public record CarrierSpecPayload(String eventId, String specCode, String specName,
                                     String carrierType, String waferSize, Integer capacity,
                                     Integer cleanLimit, Integer useCountLimit,
                                     Integer usageTimeLimitMinutes, Long version,
                                     String state, String tenantId) {
    }

    /**
     * 规格状态发布（create/update/启停/删除）：state=ACTIVE 可选型批量创建；
     * DISABLED 投影标记不可选（存量实例不受影响）。
     */
    public void publish(CimCarrierSpec spec, String state) {
        long version = spec.getVersion() == null ? 0L : spec.getVersion();
        CarrierSpecPayload payload = new CarrierSpecPayload(
                idGenerator.nextId(), spec.getSpecCode(), spec.getSpecName(),
                spec.getCarrierType(), spec.getWaferSize(), spec.getCapacity(),
                spec.getCleanLimit(), spec.getUseCountLimit(), spec.getUsageTimeLimitMinutes(),
                version, state, spec.getTenantId());
        OutboxIntegrationEventPublisher outbox = outboxProvider.getIfAvailable();
        if (outbox == null) {
            log.debug("[carrier-spec] MQ 未装配，跳过 outbox 发布: spec={}", spec.getSpecCode());
            return;
        }
        try {
            IntegrationEvent event = IntegrationEvent.builder()
                    .topic(TOPIC)
                    .type(TYPE)
                    .aggregateType(AGGREGATE_TYPE)
                    .aggregateId(spec.getSpecCode())
                    .version(version)
                    .payloadType(CarrierSpecPayload.class.getName())
                    .payload(objectMapper.writeValueAsString(payload))
                    .headers(java.util.Map.of(
                            "tenantId", spec.getTenantId() == null ? "" : spec.getTenantId(),
                            "triggerRef", "CARRIER_SPEC:" + state))
                    .build();
            outbox.publish(event);
            log.info("[carrier-spec] outbox 入队: spec={} state={} version={}",
                    spec.getSpecCode(), state, version);
        } catch (Exception e) {
            // 序列化/落 outbox 失败 = 本次业务变更没下发，必须让事务回滚（fail-fast）
            throw new IllegalStateException("载具规格发布事件失败: " + spec.getSpecCode(), e);
        }
    }
}
