package com.cim.mds.server.distribution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mq.OutboxIntegrationEventPublisher;
import com.cim.mq.core.IntegrationEvent;
import com.cim.mq.serialize.EventSerializer;
import com.cim.mq.serialize.JacksonEventSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * MDS 发布器验收：无 broker 不阻断（no-op）、有 broker 经 outbox 发正确载荷、
 * 序列化失败 fail-fast（避免「改了没下发」）。
 */
class MdReleasePublisherTest {

    @Test
    void noBrokerDoesNotBlockBusinessWrite() throws Exception {
        MdReleasePublisher publisher = publisher(null);
        publisher.publishFlow(flow(), STATE_ACTIVE); // 不抛异常
    }

    @Test
    void publishesThinPayloadToOutbox() throws Exception {
        CapturingOutbox outbox = new CapturingOutbox();
        MdReleasePublisher publisher = publisher(outbox);

        publisher.publishFlow(flow(), STATE_ACTIVE);

        assertThat(outbox.events).hasSize(1);
        IntegrationEvent e = outbox.events.get(0);
        assertThat(e.topic()).isEqualTo(MdReleasePublisher.TOPIC);
        assertThat(e.type()).isEqualTo(MdReleasePublisher.TYPE);
        assertThat(e.aggregateType()).isEqualTo(MdReleasePublisher.AGGREGATE_TYPE);
        assertThat(e.header("triggerRef")).isEqualTo("FLOW_STATE:ACTIVE");

        MdReleasedPayload p = new ObjectMapper().findAndRegisterModules().readValue(e.payload(), MdReleasedPayload.class);
        assertThat(p.domain()).isEqualTo("FLOW");
        assertThat(p.entityCode()).isEqualTo("FLOW-001");
        assertThat(p.state()).isEqualTo(STATE_ACTIVE);
        assertThat(p.mdsVersion()).isEqualTo(7L);
        assertThat(p.payloadRef()).contains("mds://flow/");
        // 建模态 XML 不进事件载荷
        assertThat(e.payload()).doesNotContain("<flow");
    }

    @Test
    void serializationFailureFailsFast() {
        OutboxIntegrationEventPublisher broken = new OutboxIntegrationEventPublisher(null, null) {
            @Override
            public void publish(IntegrationEvent event) {
                throw new IllegalStateException("outbox down");
            }
        };
        MdReleasePublisher publisher = publisher(broken);
        assertThatThrownBy(() -> publisher.publishFlow(flow(), STATE_DISABLED))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MDS 发布事件失败");
    }

    @SuppressWarnings("unchecked")
    private static MdReleasePublisher publisher(OutboxIntegrationEventPublisher outbox) {
        ObjectProvider<OutboxIntegrationEventPublisher> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(outbox);
        return new MdReleasePublisher(provider, () -> "rel-test", new ObjectMapper().findAndRegisterModules());
    }

    private static final String STATE_ACTIVE = "ACTIVE";
    private static final String STATE_DISABLED = "DISABLED";

    private static MdReleasePublisher.FlowState flow() {
        return new MdReleasePublisher.FlowState(
                "mds-flow-001", "FLOW-001", "测试工艺", 7L, "default");
    }

    /** 录制型 outbox：不依赖真实发件箱表/JDBC。 */
    private static final class CapturingOutbox extends OutboxIntegrationEventPublisher {
        private final List<IntegrationEvent> events = new ArrayList<>();
        private final EventSerializer serializer = new JacksonEventSerializer(new ObjectMapper().findAndRegisterModules());

        CapturingOutbox() {
            super(null, null);
        }

        @Override
        public void publish(IntegrationEvent event) {
            // 触发一次序列化，确保载荷真的是可解析 JSON（不依赖 store）
            serializer.serialize(event);
            events.add(event);
        }
    }
}
