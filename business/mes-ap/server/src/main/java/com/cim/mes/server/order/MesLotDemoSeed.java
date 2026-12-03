package com.cim.mes.server.order;

import java.math.BigDecimal;
import java.util.Set;

import com.cim.mes.server.order.domain.LotCommand;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotService;
import com.cim.mes.server.order.domain.LotType;
import com.cim.mes.server.order.domain.ProductOrder;
import com.cim.mes.server.order.domain.ProductOrderRepository;
import com.cim.mes.server.order.domain.WorkOrder;
import com.cim.mes.server.order.domain.WorkOrderRepository;
import com.cim.mes.server.order.domain.WorkOrderService;
import com.cim.mes.server.order.domain.WorkOrderStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 批次演示种子：在已拆满的演示工单上建一张批次，让 Lot 页与履历可直接试。
 *
 * <p>走 {@link LotService#create} 守门，不绕过数量/窗口规则；按工单已有批次判重，
 * 重复启动幂等。{@link com.cim.spring.support.seed.DemoSeed} 失败仅告警。</p>
 */
public final class MesLotDemoSeed {

    private MesLotDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        private final ProductOrderRepository productOrderRepository;
        private final WorkOrderRepository workOrderRepository;
        private final LotRepository lotRepository;
        private final WorkOrderService workOrderService;
        private final LotService lotService;

        @Override
        public String id() {
            return "mes-lot-demo";
        }

        @Override
        public Set<String> dependsOn() {
            return Set.of("mes-order-demo");
        }

        @Override
        public void seed() {
            try {
                ProductOrder order = productOrderRepository
                        .findByExternalSystemAndExternalOrderNoAndExternalLineNoAndDeletedFalse(
                                "DEMO", "DEMO-PO-001", "1")
                        .orElse(null);
                if (order == null) {
                    return;
                }
                WorkOrder wo = workOrderRepository.findByProductOrderIdAndDeletedFalse(order.getId())
                        .stream().findFirst().orElse(null);
                if (wo == null || !lotRepository.findByWorkOrderIdAndDeletedFalse(wo.getId()).isEmpty()) {
                    return;  // 幂等：该工单已有批次就不再种
                }
                if (wo.getStatus() == WorkOrderStatus.CREATED) {
                    workOrderService.release(wo.getWorkOrderNo());
                }
                if (wo.getStatus() != WorkOrderStatus.RELEASED && wo.getStatus() != WorkOrderStatus.RUNNING) {
                    return;
                }
                lotService.create(new LotCommand(
                        wo.getWorkOrderNo(), new BigDecimal("3"), "EA", LotType.PRODUCTION,
                        "FOUP-DEMO-01", 25, wo.getScheduledStartAt(), wo.getScheduledEndAt(),
                        "演示批次", "demo-seed"));
                log.info("[mes-lot-demo] 演示批次已建立: {}", wo.getWorkOrderNo());
            } catch (Exception e) {
                log.warn("[mes-lot-demo] 演示批次跳过: {}", e.getMessage());
            }
        }
    }
}
