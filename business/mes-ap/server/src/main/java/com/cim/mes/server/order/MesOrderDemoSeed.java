package com.cim.mes.server.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrder;
import com.cim.mes.server.order.domain.ProductOrderCommand;
import com.cim.mes.server.order.domain.ProductOrderRepository;
import com.cim.mes.server.order.domain.ProductOrderService;
import com.cim.mes.server.order.domain.ProductOrderStatus;
import com.cim.mes.server.order.domain.WorkOrderRepository;
import com.cim.mes.server.order.domain.WorkOrderService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 生产订单/工单演示种子——让 MES 起步时列表非空、拆单链路可直接试。
 *
 * <p>全部通过领域服务写入：ERP 演示单走 {@code applyErp}（业务键+版本单调幂等），
 * 工单走 {@code WorkOrderService.create}（数量/窗口守门不绕过）。本地草稿用固定
 * orderName 做幂等标记。{@link com.cim.spring.support.seed.DemoSeed} 失败仅告警。</p>
 */
public final class MesOrderDemoSeed {

    private MesOrderDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        private static final String DEMO_SYSTEM = "DEMO";
        private static final String DEMO_FLOW = "FLOW-DEMO-01";
        private static final String DRAFT_NAME = "【演示】本地草稿-可编辑";
        private static final LocalDateTime WINDOW_START = LocalDateTime.parse("2026-12-10T08:00:00");
        private static final LocalDateTime WINDOW_END = LocalDateTime.parse("2026-12-12T18:00:00");

        private final ProductOrderService productOrderService;
        private final ProductOrderRepository productOrderRepository;
        private final WorkOrderService workOrderService;
        private final WorkOrderRepository workOrderRepository;

        @Override
        public String id() {
            return "mes-order-demo";
        }

        @Override
        public Set<String> dependsOn() {
            return Set.of("mes-product-projection-demo", "mes-flow-projection-demo");
        }

        @Override
        public void seed() {
            try {
                // 已拆满：6 + 4 = 10，演示数量守恒与 IN_PROGRESS
                seedErpOrder("DEMO-PO-001", "DEMO-PROD-01", "10", List.of("6", "4"));
            } catch (Exception e) {
                log.warn("[mes-order-demo] 已拆演示单跳过: {}", e.getMessage());
            }
            try {
                // 留有 8 的待拆量，可直接试拆单/排程窗口/撤销回退
                seedErpOrder("DEMO-PO-002", "DEMO-PROD-03", "8", List.of());
            } catch (Exception e) {
                log.warn("[mes-order-demo] 待拆演示单跳过: {}", e.getMessage());
            }
            try {
                seedLocalDraft();
            } catch (Exception e) {
                log.warn("[mes-order-demo] 本地草稿跳过: {}", e.getMessage());
            }
            log.info("[mes-order-demo] 生产订单/工单演示种子完成");
        }

        private void seedErpOrder(String externalNo, String productCode, String qty, List<String> splits) {
            ProductOrderCommand cmd = new ProductOrderCommand(
                    OrderSource.ERP, DEMO_SYSTEM, externalNo, "1", 1L,
                    "【演示】" + externalNo, productCode, "V1", "演示产品描述",
                    new BigDecimal(qty), "EA", 5, null, WINDOW_START, WINDOW_END,
                    ProductOrderCommand.ACTION_UPSERT, "demo-seed");
            productOrderService.applyErp(cmd);  // 重复启动: 旧版本 → SKIPPED

            ProductOrder order = productOrderRepository
                    .findByExternalSystemAndExternalOrderNoAndExternalLineNoAndDeletedFalse(
                            DEMO_SYSTEM, externalNo, "1")
                    .orElseThrow(() -> new IllegalStateException("演示单未落库: " + externalNo));
            if (order.getStatus() == ProductOrderStatus.RECEIVED) {
                productOrderService.confirm(order.getOrderNo());  // auto-confirm 关闭时也能拆
            }
            if (splits.isEmpty()
                    || !workOrderRepository.findByProductOrderIdAndDeletedFalse(order.getId()).isEmpty()) {
                return;
            }
            for (String split : splits) {
                workOrderService.create(order.getOrderNo(), DEMO_FLOW, new BigDecimal(split),
                        null, null, null, null, WINDOW_START.plusHours(1), WINDOW_END.minusHours(1));
            }
        }

        private void seedLocalDraft() {
            boolean exists = productOrderRepository.findByDeletedFalseOrderByCreateTimeDesc().stream()
                    .anyMatch(o -> DRAFT_NAME.equals(o.getOrderName()));
            if (exists) {
                return;
            }
            productOrderService.createLocal(new ProductOrderCommand(
                    OrderSource.LOCAL, null, null, null, null, DRAFT_NAME, "DEMO-PROD-02", "V1",
                    "本地草稿，可直接编辑后确认", new BigDecimal("20"), "EA", 3, null,
                    WINDOW_START, WINDOW_END, ProductOrderCommand.ACTION_UPSERT, null));
        }
    }
}
