package com.cim.mes.server.order.interfaces.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrder;
import com.cim.mes.server.order.domain.ProductOrderStatus;
import com.cim.mes.server.order.domain.WorkOrder;
import com.cim.mes.server.order.domain.WorkOrderRepository;
import com.cim.mq.OutboxIntegrationEventPublisher;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

/**
 * ERP 回传契约验收：工单级实际路线版本（routes）必须成对出现在载荷里。
 *
 * <p>行业裁决：route_id + version 成对回传，ERP 侧对账「派的工艺 vs 实跑的工艺」。
 * 纯 Mockito 单测（不起 Spring 上下文），MQ publisher 用捕获桩。</p>
 */
@ExtendWith(MockitoExtension.class)
class ErpOrderEventPortTest {

    @Mock
    private ObjectProvider<OutboxIntegrationEventPublisher> outboxProvider;
    @Mock
    private OutboxIntegrationEventPublisher outbox;
    @Mock
    private IdGenerator idGenerator;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final WorkOrderRepository workOrderRepository = mock(WorkOrderRepository.class);

    private ErpOrderEventPort port;
    private ProductOrder order;

    @BeforeEach
    void setUp() {
        port = new ErpOrderEventPort(outboxProvider, idGenerator, objectMapper, workOrderRepository);
        order = new ProductOrder();
        order.setId("po-1");
        order.setOrderNo("PO-MES-1");
        order.setSource(OrderSource.ERP);
        order.setStatus(ProductOrderStatus.COMPLETED);
        order.setExternalSystem("ERP-X");
        order.setExternalOrderNo("PO-EXT-100");
        order.setExternalLineNo("1");
        order.setExternalVersion(2L);
        order.setQtyOrdered(new BigDecimal("10"));
        order.setQtyCompleted(new BigDecimal("10"));
        order.setQtyScrapped(BigDecimal.ZERO);
    }

    @Test
    void payloadCarriesPerWorkOrderRouteRefs() throws Exception {
        WorkOrder wo1 = new WorkOrder();
        wo1.setWorkOrderNo("WO-A");
        wo1.setFlowCode("FLOW-DEMO");
        wo1.setFlowVersion(3L);
        WorkOrder wo2 = new WorkOrder();
        wo2.setWorkOrderNo("WO-B");
        wo2.setFlowCode("FLOW-DEMO");
        wo2.setFlowVersion(3L);
        when(workOrderRepository.findByProductOrderIdAndDeletedFalse("po-1"))
                .thenReturn(List.of(wo1, wo2));
        when(outboxProvider.getIfAvailable()).thenReturn(outbox);
        when(idGenerator.nextId()).thenReturn("evt-1");

        port.productOrderStatus(order, "COMPLETED");

        ArgumentCaptor<IntegrationEvent> captor = ArgumentCaptor.forClass(IntegrationEvent.class);
        verify(outbox).publish(captor.capture());
        IntegrationEvent event = captor.getValue();

        // IntegrationEvent 是线缆格式类（字段私有无 getter），用反射读信封
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(event, "topic"))
                .isEqualTo(ErpOrderEventPort.TOPIC);
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(event, "aggregateId"))
                .isEqualTo("ERP-X:PO-EXT-100:1");
        String payloadJson = (String) org.springframework.test.util.ReflectionTestUtils.getField(event, "payload");
        ErpOrderEventPort.ErpOrderStatusPayload payload = objectMapper.readValue(
                payloadJson, ErpOrderEventPort.ErpOrderStatusPayload.class);
        assertThat(payload.routes()).hasSize(2);
        assertThat(payload.routes().get(0).workOrderNo()).isEqualTo("WO-A");
        assertThat(payload.routes().get(0).flowCode()).isEqualTo("FLOW-DEMO");
        assertThat(payload.routes().get(0).flowVersion()).isEqualTo(3L);
        assertThat(payload.qtyCompleted()).isEqualTo("10");
        assertThat(payload.status()).isEqualTo("COMPLETED");
    }

    @Test
    void localOrderIsNeverReported() {
        order.setSource(OrderSource.LOCAL);
        // LOCAL 来源在调 getIfAvailable 之前就返回——不桩 outboxProvider（严格 Mockito）
        port.productOrderStatus(order, "CONFIRMED");
        verify(outbox, org.mockito.Mockito.never()).publish(any());
    }
}
