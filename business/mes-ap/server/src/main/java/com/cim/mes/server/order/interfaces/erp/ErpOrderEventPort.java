package com.cim.mes.server.order.interfaces.erp;

import java.time.Instant;
import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.order.domain.OrderEventPort;
import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrder;
import com.cim.mes.server.order.domain.WorkOrderRepository;
import com.cim.mq.OutboxIntegrationEventPublisher;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 出站桥：领域状态 → ERP 回传事件（同事务写 outbox）。
 *
 * <p>领域层只认 {@link OrderEventPort}，ERP 字段名/主题/载荷只在本类出现。
 * 本地来源订单不回传 ERP（没有外部接收方）；ERP 来源才发。
 * MQ 未装配时 no-op——用 {@link ObjectProvider#getIfAvailable()} 而非注册 NoOp bean，
 * 否则会挡住 {@code @ConditionalOnMissingBean} 的自动装配（平台已实踩）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ErpOrderEventPort implements OrderEventPort {

    public static final String TOPIC = "mes.product.order.status.changed";
    public static final String TYPE = "PRODUCT_ORDER_STATUS_CHANGED";
    public static final String AGGREGATE_TYPE = "PRODUCT_ORDER";

    private final ObjectProvider<OutboxIntegrationEventPublisher> outboxProvider;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;
    private final WorkOrderRepository workOrderRepository;

    /**
     * 工单级实际路线引用——行业契约要求 {@code route_id + version} 成对回传，
     * ERP 侧才能对账「派的工艺 vs 实跑的工艺」（P0 各工单同挂一条 Flow，
     * 版本取建单时投影快照；P2 分工单换版后按工单各自快照）。
     */
    public record RouteRef(String workOrderNo, String flowCode, Long flowVersion) {
    }

    /** 回传载荷——状态、数量与工单级实际路线版本，不含工序明细（方案裁决 F）。 */
    public record ErpOrderStatusPayload(
            String eventId,
            String externalSystem,
            String externalOrderNo,
            String externalLineNo,
            Long externalVersion,
            String mesOrderNo,
            String status,
            String reason,
            String qtyOrdered,
            String qtyCompleted,
            String qtyScrapped,
            List<RouteRef> routes,
            String occurredAt) {
    }

    @Override
    public void productOrderStatus(ProductOrder order, String reason) {
        if (order.getSource() != OrderSource.ERP) {
            return;
        }
        OutboxIntegrationEventPublisher outbox = outboxProvider.getIfAvailable();
        if (outbox == null) {
            log.debug("[mes-erp-acl] MQ 未装配，跳过回传: order={} reason={}", order.getOrderNo(), reason);
            return;
        }
        try {
            List<RouteRef> routes = workOrderRepository
                    .findByProductOrderIdAndDeletedFalse(order.getId()).stream()
                    .map(w -> new RouteRef(w.getWorkOrderNo(), w.getFlowCode(), w.getFlowVersion()))
                    .toList();
            ErpOrderStatusPayload payload = new ErpOrderStatusPayload(
                    idGenerator.nextId(),
                    order.getExternalSystem(),
                    order.getExternalOrderNo(),
                    order.getExternalLineNo(),
                    order.getExternalVersion(),
                    order.getOrderNo(),
                    order.getStatus().name(),
                    reason,
                    order.getQtyOrdered().toPlainString(),
                    order.getQtyCompleted().toPlainString(),
                    order.getQtyScrapped().toPlainString(),
                    routes,
                    Instant.now().toString());

            IntegrationEvent event = IntegrationEvent.builder()
                    .topic(TOPIC)
                    .type(TYPE)
                    .aggregateType(AGGREGATE_TYPE)
                    .aggregateId(order.getExternalSystem() + ":" + order.getExternalOrderNo()
                            + ":" + (order.getExternalLineNo() == null ? "1" : order.getExternalLineNo()))
                    .version(order.getExternalVersion() == null ? 0L : order.getExternalVersion())
                    .payloadType(ErpOrderStatusPayload.class.getName())
                    .payload(objectMapper.writeValueAsString(payload))
                    .headers(java.util.Map.of("sourceSystem",
                            order.getExternalSystem() == null ? "" : order.getExternalSystem()))
                    .build();
            outbox.publish(event);
            log.info("[mes-erp-acl] 回传入队: order={} status={} reason={}",
                    order.getOrderNo(), order.getStatus(), reason);
        } catch (Exception e) {
            // 业务已改但没发出去 = 对账不一致，必须让事务回滚
            throw new IllegalStateException("ERP 订单回传失败: order=" + order.getOrderNo(), e);
        }
    }
}
