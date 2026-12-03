package com.cim.mes.server.order.interfaces.erp;

import java.util.Map;

import com.cim.mes.server.order.domain.ProductOrderCommand;
import com.cim.mes.server.order.domain.ProductOrderService;
import com.cim.mq.core.IntegrationEvent;
import com.cim.mq.listener.MqListener;
import com.cim.spring.support.web.BizException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * ERP 生产订单入站防腐层：MQ 事件 → 线缆 DTO → 翻译 → 领域服务。
 *
 * <p>永久性错误（报文非法 / 映射缺失 / 状态冲突）写 inbox 不重试；
 * 瞬时故障（DB、序列化框架异常）抛 RuntimeException 交 MQ 框架重试/死信。
 * 设计依据：docs/business/mes-ap/server/product-order-work-order-design.md §5。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ErpOrderIngestService {

    public static final String TOPIC = "erp.product.order.changed";
    public static final String TYPE = "ERP_PRODUCT_ORDER_CHANGED";
    public static final String AGGREGATE_TYPE = "ERP_PRODUCT_ORDER";
    public static final String GROUP = "mes-order-ingest";

    private final ObjectMapper objectMapper;
    private final ErpOrderTranslator translator;
    private final ProductOrderService productOrderService;
    private final ErpOrderInboxService inboxService;

    /** MQ 入口：框架已包裹 eventId 幂等 + 重试 + 死信。 */
    @MqListener(topic = TOPIC, group = GROUP)
    public void onErpOrderChanged(IntegrationEvent event) {
        process(event);
    }

    /**
     * 处理一条事件。
     *
     * @return true = 已落领域表；false = 永久性失败已写 inbox
     */
    public boolean process(IntegrationEvent event) {
        ErpOrderMessage msg = null;
        try {
            msg = objectMapper.readValue(event.payload(), ErpOrderMessage.class);
            ProductOrderCommand cmd = translator.translate(msg,
                    "mes://order-inbox/" + event.id());
            ProductOrderService.IngestOutcome outcome = productOrderService.applyErp(cmd);
            log.info("[mes-erp-acl] 应用成功: system={} order={} line={} outcome={}",
                    msg.externalSystem(), msg.externalOrderNo(), cmd.defaultLineNo(), outcome);
            return true;
        } catch (JsonProcessingException | ErpTranslationException | BizException e) {
            // 参数/映射/状态类错误：重试永远不会成功，写待办箱
            recordFailure(event, msg, e);
            return false;
        } catch (RuntimeException e) {
            // 瞬时故障不吞，交框架重试 → 死信
            throw new IllegalStateException("处理 ERP 订单事件失败: eventId=" + event.id(), e);
        }
    }

    /** 人工重放一条 inbox case（修好映射后调用）。 */
    public boolean retry(String caseNo) {
        ErpOrderInbox c = inboxService.require(caseNo);
        IntegrationEvent event = IntegrationEvent.builder()
                .id(c.getEventId() == null ? c.getCaseNo() : c.getEventId())
                .topic(TOPIC)
                .type(TYPE)
                .aggregateType(AGGREGATE_TYPE)
                .aggregateId(c.getSourceSystem() + ":" + c.getExternalOrderNo() + ":" + c.getExternalLineNo())
                .version(c.getExternalVersion() == null ? 0L : c.getExternalVersion())
                .payloadType(ErpOrderMessage.class.getName())
                .payload(c.getRawPayload())
                .headers(Map.of("sourceSystem", c.getSourceSystem()))
                .build();
        boolean ok = process(event);
        if (ok) {
            inboxService.resolve(caseNo, "manual-replay");
        }
        return ok;
    }

    private void recordFailure(IntegrationEvent event, ErpOrderMessage msg, Exception e) {
        String lineNo = msg == null || msg.externalLineNo() == null || msg.externalLineNo().isBlank()
                ? "1" : msg.externalLineNo();
        long version = msg == null || msg.externalVersion() == null
                ? event.version() : msg.externalVersion();
        String system = msg == null ? event.header("sourceSystem") : msg.externalSystem();
        String orderNo = msg == null || msg.externalOrderNo() == null
                ? event.aggregateId() : msg.externalOrderNo();

        inboxService.record(system, orderNo, lineNo, version, event.id(),
                event.payload(), ErpOrderInboxService.errorCodeOf(e), e.getMessage());
        log.warn("[mes-erp-acl] 永久失败写 inbox: system={} order={} line={} code={} msg={}",
                system, orderNo, lineNo, ErpOrderInboxService.errorCodeOf(e), e.getMessage());
    }
}
