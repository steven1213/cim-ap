package com.cim.mds.server.equipment;

import com.cim.core.port.IdGenerator;
import com.cim.mq.OutboxIntegrationEventPublisher;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 设备发布器——设备创建/更新/改状态/删除后经 outbox 下发 MES 设备执行域投影
 * （设备执行域设计 §2.1）。
 *
 * <p><b>独立主题 {@code mds.equipment.changed}</b>：设备投影是 MES TrackIn 校验链
 * （存在性/SBY 硬门/互斥）的数据源，不复用 {@code mds.md.released} 通用契约。</p>
 *
 * <p><b>MQ 未装配时 no-op</b>：{@link ObjectProvider#getIfAvailable()}（不注册 NoOp
 * bean，避免挡下游 @ConditionalOnMissingBean——已实踩的坑）。调用方必须在
 * {@code @Transactional} 内（outbox 硬约束）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EquipmentEventPublisher {

    /** MES 消费端主题一致（设备执行域设计 §2.1）。 */
    public static final String TOPIC = "mds.equipment.changed";
    public static final String TYPE = "EQUIPMENT_CHANGED";
    public static final String AGGREGATE_TYPE = "EQUIPMENT";
    public static final String STATE_ACTIVE = "ACTIVE";
    public static final String STATE_DISABLED = "DISABLED";

    private final ObjectProvider<OutboxIntegrationEventPublisher> outboxProvider;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    /**
     * 设备变更载荷（跨域值对象：只传基本类型——包边界棘轮口径；
     * MES 幂等键 (EQUIPMENT, equipment_code)）。stateCode 为当前状态快照
     * （投影初始值；此后 MES 执行态自行演进）。
     */
    public record EquipmentPayload(String eventId, String equipmentCode, String equipmentName,
                                   String classCode, String waferSizes,
                                   Integer batchMin, Integer batchMax,
                                   String stateCode, Long version,
                                   String state, String tenantId) {
    }

    /** 设备变更发布（create/update/changeState/delete）：delete/state 下发 DISABLED。 */
    public void publish(CimEquipment equipment, String state) {
        long version = equipment.getVersion() == null ? 0L : equipment.getVersion();
        EquipmentPayload payload = new EquipmentPayload(
                idGenerator.nextId(), equipment.getEquipmentCode(), equipment.getEquipmentName(),
                equipment.getClassCode(), equipment.getWaferSizes(),
                equipment.getBatchMin(), equipment.getBatchMax(),
                equipment.getStateCode(), version, state, equipment.getTenantId());
        OutboxIntegrationEventPublisher outbox = outboxProvider.getIfAvailable();
        if (outbox == null) {
            log.debug("[equipment] MQ 未装配，跳过 outbox 发布: eqp={}", equipment.getEquipmentCode());
            return;
        }
        try {
            IntegrationEvent event = IntegrationEvent.builder()
                    .topic(TOPIC)
                    .type(TYPE)
                    .aggregateType(AGGREGATE_TYPE)
                    .aggregateId(equipment.getEquipmentCode())
                    .version(version)
                    .payloadType(EquipmentPayload.class.getName())
                    .payload(objectMapper.writeValueAsString(payload))
                    .headers(java.util.Map.of(
                            "tenantId", equipment.getTenantId() == null ? "" : equipment.getTenantId(),
                            "triggerRef", "EQUIPMENT:" + state))
                    .build();
            outbox.publish(event);
            log.info("[equipment] outbox 入队: eqp={} state={} version={}",
                    equipment.getEquipmentCode(), state, version);
        } catch (Exception e) {
            // 序列化/落 outbox 失败 = 本次业务变更没下发，必须让事务回滚（fail-fast）
            throw new IllegalStateException("设备发布事件失败: " + equipment.getEquipmentCode(), e);
        }
    }
}
