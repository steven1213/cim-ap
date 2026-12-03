package com.cim.mes.server.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotCommand;
import com.cim.mes.server.order.domain.LotEventRepository;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotService;
import com.cim.mes.server.order.domain.LotStatus;
import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrder;
import com.cim.mes.server.order.domain.ProductOrderCommand;
import com.cim.mes.server.order.domain.ProductOrderRepository;
import com.cim.mes.server.order.domain.ProductOrderService;
import com.cim.mes.server.order.domain.WorkOrder;
import com.cim.mes.server.order.domain.WorkOrderRepository;
import com.cim.mes.server.order.domain.WorkOrderService;
import com.cim.mes.server.order.domain.WorkOrderStatus;
import com.cim.mes.server.projection.MesMdProjection;
import com.cim.mes.server.projection.MesMdProjectionRepository;
import com.cim.spring.support.web.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/** 批次三条硬规则验收：数量守恒、窗口守门、作废回退与留痕。 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mes-lot-test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "cim.mq.enabled=false"
})
class LotServiceTest {

    private static final LocalDateTime PO_START = LocalDateTime.parse("2026-12-20T08:00:00");
    private static final LocalDateTime PO_END = LocalDateTime.parse("2026-12-22T18:00:00");

    @Autowired private ProductOrderService productOrderService;
    @Autowired private ProductOrderRepository productOrderRepository;
    @Autowired private WorkOrderService workOrderService;
    @Autowired private WorkOrderRepository workOrderRepository;
    @Autowired private LotService lotService;
    @Autowired private LotRepository lotRepository;
    @Autowired private LotEventRepository lotEventRepository;
    @Autowired private MesMdProjectionRepository projectionRepository;

    @BeforeEach
    void clean() {
        lotEventRepository.deleteAll();
        lotRepository.deleteAll();
        workOrderRepository.deleteAll();
        productOrderRepository.deleteAll();
        projectionRepository.deleteAll();
    }

    @Test
    void lotQuantityNeverExceedsReleasedWorkOrderQuantity() {
        WorkOrder wo = releasedWorkOrder("6");

        assertKey(() -> lotService.create(cmd(wo, "7", null, null)), "mes.biz.lot.qtyExceeded");
        Lot lot = lotService.create(cmd(wo, "6", null, null));
        assertThat(lot.getLotNo()).startsWith("LOT-");
        assertThat(lot.getUom()).isEqualTo("EA");
        assertThat(lot.getProductCode()).isEqualTo("PRODUCT-LOT");
        assertKey(() -> lotService.create(cmd(wo, "1", null, null)), "mes.biz.lot.qtyExceeded");
        assertThat(workOrderRepository.findByWorkOrderNoAndDeletedFalse(wo.getWorkOrderNo()).orElseThrow()
                .getQtyLotAssigned()).isEqualByComparingTo("6");

        // 作废后占用回到工单，可重新建满
        lotService.cancel(lot.getLotNo(), "TEST");
        assertThat(workOrderRepository.findByWorkOrderNoAndDeletedFalse(wo.getWorkOrderNo()).orElseThrow()
                .getQtyLotAssigned()).isEqualByComparingTo("0");
        assertThat(lotService.create(cmd(wo, "6", null, null)).getQty()).isEqualByComparingTo("6");
    }

    @Test
    void lotScheduleMustStayInsideWorkOrderWindow() {
        WorkOrder wo = releasedWorkOrder("6");

        assertKey(() -> lotService.create(cmd(wo, "1", PO_START.minusHours(1), PO_END)),
                "mes.biz.lot.windowOutOfRange");
        assertKey(() -> lotService.create(cmd(wo, "1", PO_START, PO_END.plusMinutes(1))),
                "mes.biz.lot.windowOutOfRange");
        assertKey(() -> lotService.create(cmd(wo, "1", PO_END, PO_START)), "mes.biz.lot.windowInvalid");
        assertKey(() -> lotService.create(cmd(wo, "1", PO_START, null)), "mes.biz.lot.windowInvalid");

        Lot ok = lotService.create(cmd(wo, "1", PO_START, PO_END));
        assertThat(ok.getScheduledStartAt()).isEqualTo(PO_START);
        assertThat(ok.getScheduledEndAt()).isEqualTo(PO_END);

        // 工单无排程窗口时不允许批次排程
        WorkOrder noWindow = releasedWorkOrderWithoutWindow("6");
        assertKey(() -> lotService.create(cmd(noWindow, "1", PO_START, PO_END)),
                "mes.biz.lot.windowMissing");
    }

    @Test
    void cancelLeavesTraceAndReturnsOccupiedQuantity() {
        WorkOrder wo = releasedWorkOrder("6");
        Lot lot = lotService.create(cmd(wo, "4", null, null));
        assertThat(lotService.release(lot.getLotNo()).getStatus()).isEqualTo(LotStatus.RELEASED);

        Lot cancelled = lotService.cancel(lot.getLotNo(), "QUALITY_HOLD");
        assertThat(cancelled.getStatus()).isEqualTo(LotStatus.CANCELLED);
        assertThat(cancelled.getCancelledAt()).isNotNull();
        assertThat(workOrderRepository.findByWorkOrderNoAndDeletedFalse(wo.getWorkOrderNo()).orElseThrow()
                .getQtyLotAssigned()).isEqualByComparingTo("0");

        // 已发放取消留痕，不回到 CREATED；履历只追加
        assertThat(lotEventRepository.findByLotNoAndDeletedFalseOrderByOccurredAtAsc(lot.getLotNo()))
                .extracting(e -> e.getEventType())
                .containsExactly("CREATE", "RELEASE", "CANCEL");
        assertKey(() -> lotService.cancel(lot.getLotNo(), "TEST"), "mes.biz.lot.cancelInvalid");
        assertKey(() -> lotService.release(lot.getLotNo()), "mes.biz.lot.statusInvalid");
    }

    @Test
    void workOrderWithOpenLotsCannotBeCancelled() {
        WorkOrder wo = releasedWorkOrder("6");
        lotService.create(cmd(wo, "4", null, null));
        assertKey(() -> workOrderService.cancel(wo.getWorkOrderNo()), "mes.biz.workOrder.activeLots");
    }

    @Test
    void completedLotCannotBeCancelled() {
        WorkOrder wo = releasedWorkOrder("6");
        Lot lot = lotService.create(cmd(wo, "4", null, null));
        lot.setQtyCompleted(new BigDecimal("2"));  // 已有完工事实
        lotRepository.save(lot);
        assertKey(() -> lotService.cancel(lot.getLotNo(), "TEST"), "mes.biz.lot.cancelInvalid");
    }

    @Test
    void trackedInLotCannotBeCancelled() {
        // 在机批次是设备互斥占用账：作废会让设备悬挂 PRD——必须先下机报工（收口联动裁决）
        WorkOrder wo = releasedWorkOrder("6");
        Lot lot = lotService.create(cmd(wo, "4", null, null));
        Lot released = lotService.release(lot.getLotNo()); // 发放返回的是最新托管实例（版本已随事务推进）
        released.setStepState("TRACKED_IN");
        released.setTrackInEqpId("EQP-X");
        lotRepository.save(released);
        assertKey(() -> lotService.cancel(lot.getLotNo(), "TEST"), "mes.biz.lot.cancelTrackedIn");
        assertThat(lotRepository.findByLotNoAndDeletedFalse(lot.getLotNo()).orElseThrow().getStatus())
                .isEqualTo(LotStatus.RELEASED);
    }

    @Test
    void onlyReleasedWorkOrderAcceptsLots() {
        ProductOrder order = confirmedOrder(PO_START, PO_END);
        seedActiveFlow();
        WorkOrder wo = workOrderService.create(order.getOrderNo(), "FLOW-LOT", new BigDecimal("6"),
                null, null, null, null, PO_START, PO_END);
        assertThat(wo.getStatus()).isEqualTo(WorkOrderStatus.CREATED);
        assertKey(() -> lotService.create(cmd(wo, "1", null, null)), "mes.biz.lot.workOrderNotReleased");
    }

    private LotCommand cmd(WorkOrder wo, String qty, LocalDateTime start, LocalDateTime end) {
        return new LotCommand(wo.getWorkOrderNo(), new BigDecimal(qty), null, null,
                "FOUP-TEST", 25, start, end, null, null);
    }

    private WorkOrder releasedWorkOrder(String qty) {
        ProductOrder order = confirmedOrder(PO_START, PO_END);
        seedActiveFlow();
        WorkOrder wo = workOrderService.create(order.getOrderNo(), "FLOW-LOT", new BigDecimal(qty),
                null, null, null, null, PO_START, PO_END);
        return workOrderService.release(wo.getWorkOrderNo());
    }

    private WorkOrder releasedWorkOrderWithoutWindow(String qty) {
        ProductOrder order = confirmedOrder(null, null);
        seedActiveFlow();
        WorkOrder wo = workOrderService.create(order.getOrderNo(), "FLOW-LOT", new BigDecimal(qty),
                null, null, null, null, null, null);
        return workOrderService.release(wo.getWorkOrderNo());
    }

    private ProductOrder confirmedOrder(LocalDateTime start, LocalDateTime end) {
        ProductOrderCommand cmd = new ProductOrderCommand(
                OrderSource.LOCAL, null, null, null, null, "批次测试单", "PRODUCT-LOT", "V1", "描述",
                new BigDecimal("10"), "EA", 5, null, start, end, "UPSERT", null);
        ProductOrder created = productOrderService.createLocal(cmd);
        productOrderService.confirm(created.getOrderNo());
        return productOrderService.require(created.getOrderNo());
    }

    private void seedActiveFlow() {
        if (projectionRepository
                .findFirstByDomainAndEntityCodeAndStateAndDeletedFalse("FLOW", "FLOW-LOT", "ACTIVE")
                .isPresent()) {
            return;  // 同一用例可能建多张工单，投影夹具须幂等
        }
        MesMdProjection flow = new MesMdProjection();
        flow.setReleaseId("rel-lot-test");
        flow.setEntityId("mds-FLOW-LOT");
        flow.setEntityCode("FLOW-LOT");
        flow.setDomain("FLOW");
        flow.setState("ACTIVE");
        flow.setMdsVersion(1L);
        flow.setSyncedAt(LocalDateTime.now());
        projectionRepository.save(flow);
    }

    private static void assertKey(Runnable action, String expectedKey) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getI18nKey()).isEqualTo(expectedKey));
    }
}
