package com.cim.mds.server.distribution;

import java.time.Instant;

import com.cim.core.port.IdGenerator;
import com.cim.mq.OutboxIntegrationEventPublisher;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * MDS 主数据发布器（P1：FLOW 域）——业务写与事件写同事务，经 outbox 不丢。
 *
 * <p><b>MQ 未装配时 no-op</b>：本地起步/单测无 broker，业务写入照常成功；
 * 用 {@link ObjectProvider#getIfAvailable()} 而非注册 NoOp bean——后者会挡住
 * 下游 {@code @ConditionalOnMissingBean} 的装配（指标端口已实踩的坑）。
 * 开启 {@code cim.mq.enabled=true} 后自动切换到 outbox 发布，代码零分支。</p>
 *
 * <p>调用方必须在 {@code @Transactional} 内（outbox 发布器的硬约束），
 * 这样「业务成功 ⇔ 事件存在」，不会出现改了没下发。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MdReleasePublisher {

    /** 与 mes-ap 消费端主题一致（mds-mes-integration-design §3.1）。 */
    public static final String TOPIC = "mds.md.released";
    public static final String TYPE = "MD_RELEASED";
    public static final String AGGREGATE_TYPE = "MD_RELEASE";
    public static final String DOMAIN_FLOW = "FLOW";

    private final ObjectProvider<OutboxIntegrationEventPublisher> outboxProvider;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    /** Flow 状态发布参数（值对象，跨域只传基本类型，不直引 flow 域实体——包边界棘轮口径）。 */
    public record FlowState(String id, String code, String name, Long version, String tenantId) {
    }

    /** Flow 状态发布（activate / disable / freeze 等受控动作）。 */
    public void publishFlow(FlowState flow, String state) {
        OutboxIntegrationEventPublisher outbox = outboxProvider.getIfAvailable();
        if (outbox == null) {
            log.debug("[mds-release] MQ 未装配，跳过 outbox 发布: flow={} state={}", flow.code(), state);
            return;
        }

        long mdsVersion = flow.version() == null ? 0L : flow.version();
        MdReleasedPayload payload = new MdReleasedPayload(
                idGenerator.nextId(),
                DOMAIN_FLOW,
                null,                       // Flow 无 site 绑定，订阅侧按空范围不过滤
                flow.id(),
                flow.code(),
                mdsVersion,
                state,
                flow.name(),
                "mds://flow/" + flow.id() + "/xml?v=" + mdsVersion, // 大载荷外置引用
                Instant.now().toString());

        try {
            IntegrationEvent event = IntegrationEvent.builder()
                    .topic(TOPIC)
                    .type(TYPE)
                    .aggregateType(AGGREGATE_TYPE)
                    .aggregateId(flow.id())
                    .version(mdsVersion)
                    .payloadType(MdReleasedPayload.class.getName())
                    .payload(objectMapper.writeValueAsString(payload))
                    .headers(java.util.Map.of(
                            "tenantId", flow.tenantId() == null ? "" : flow.tenantId(),
                            "triggerRef", "FLOW_STATE:" + state))
                    .build();
            outbox.publish(event);
            log.info("[mds-release] outbox 入队: flow={} state={} version={}",
                    flow.code(), state, mdsVersion);
        } catch (Exception e) {
            // 序列化/落 outbox 失败 = 本次业务变更没下发，必须让事务回滚（fail-fast）
            throw new IllegalStateException("MDS 发布事件失败: flow=" + flow.code(), e);
        }
    }
}
