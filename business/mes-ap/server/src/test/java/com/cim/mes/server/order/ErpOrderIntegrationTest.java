package com.cim.mes.server.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotClass;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotStatus;
import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrder;
import com.cim.mes.server.order.domain.ProductOrderCommand;
import com.cim.mes.server.order.domain.ProductOrderService;
import com.cim.mes.server.order.domain.ProductOrderStatus;
import com.cim.mes.server.order.domain.ProductOrderRepository;
import com.cim.mes.server.order.domain.WorkOrder;
import com.cim.mes.server.order.domain.WorkOrderRepository;
import com.cim.mes.server.order.domain.WorkOrderService;
import com.cim.mes.server.order.domain.WorkOrderStatus;
import com.cim.mes.server.order.interfaces.erp.ErpCodeMapping;
import com.cim.mes.server.order.interfaces.erp.ErpCodeMappingRepository;
import com.cim.mes.server.order.interfaces.erp.ErpOrderInbox;
import com.cim.mes.server.order.interfaces.erp.ErpOrderInboxRepository;
import com.cim.mes.server.order.interfaces.erp.ErpOrderIngestService;
import com.cim.mes.server.order.interfaces.erp.ErpOrderMessage;
import com.cim.mes.server.order.interfaces.erp.ErpOrderTranslator;
import com.cim.mes.server.order.interfaces.erp.ErpTranslationException;
import com.cim.mes.server.order.interfaces.erp.MappingType;
import com.cim.mes.server.projection.MesMdProjection;
import com.cim.mes.server.projection.MesMdProjectionRepository;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/**
 * ERP 订单防腐层验收：翻译边界 / 幂等键 / 版本单调 / 待办箱 / 数量守恒。
 *
 * <p>MQ 关闭：@MqListener 不注册，直接调 {@code process} 验业务语义；
 * 独立 H2 库名防串库（平台测试约定）。</p>
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mes-order-test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "cim.mq.enabled=false"
})
class ErpOrderIntegrationTest {

    @Autowired private ErpOrderTranslator translator;
    @Autowired private ErpCodeMappingRepository mappingRepository;
    @Autowired private ProductOrderService productOrderService;
    @Autowired private ProductOrderRepository productOrderRepository;
    @Autowired private WorkOrderService workOrderService;
    @Autowired private WorkOrderRepository workOrderRepository;
    @Autowired private LotRepository lotRepository;
    @Autowired private ErpOrderIngestService ingestService;
    @Autowired private ErpOrderInboxRepository inboxRepository;
    @Autowired private MesMdProjectionRepository projectionRepository;
    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void clean() {
        inboxRepository.deleteAll();
        workOrderRepository.deleteAll();
        productOrderRepository.deleteAll();
        mappingRepository.deleteAll();
        projectionRepository.deleteAll();
    }

    @Test
    void translatorRejectsMissingMappingAndTranslatesAfterSeed() {
        ErpOrderMessage msg = message("PO-EXT-100", "1L", "MAT-100", "PLANT-100", "100", "UPSERT");

        assertThatThrownBy(() -> translator.translate(msg, "ref-1"))
                .isInstanceOf(ErpTranslationException.class)
                .hasMessageContaining(MappingType.PLANT.name());

        seedMappings();

        ProductOrderCommand cmd = translator.translate(msg, "ref-1");
        assertThat(cmd.source()).isEqualTo(OrderSource.ERP);
        assertThat(cmd.externalOrderNo()).isEqualTo("PO-EXT-100");
        assertThat(cmd.externalLineNo()).isEqualTo("1");
        assertThat(cmd.externalVersion()).isEqualTo(1L);
        assertThat(cmd.productCode()).isEqualTo("PRODUCT-100");   // 站点覆盖优先于通用映射
        // Site 只用于 ACL 选路，不随订单落库
        assertThat(cmd.uom()).isEqualTo("EA");
        assertThat(cmd.qtyOrdered()).isEqualByComparingTo("100");
        assertThat(cmd.priority()).isEqualTo(5);
        // 自由文本/版本/计划窗口透传（文本无需映射，时间解析为 UTC）
        assertThat(cmd.orderName()).isEqualTo("ERP订单-PO-EXT-100");
        assertThat(cmd.productVersion()).isEqualTo("V1");
        assertThat(cmd.productDescription()).isEqualTo("产品描述-MAT-100");
        assertThat(cmd.plannedStartAt()).isEqualTo(LocalDateTime.parse("2026-12-30T08:00:00"));
        assertThat(cmd.plannedEndAt()).isEqualTo(LocalDateTime.parse("2026-12-31T18:00:00"));
    }

    @Test
    void ingestIsIdempotentAndVersionMonotonic() {
        seedMappings();
        ErpOrderMessage v1 = message("PO-EXT-101", "1L", "MAT-100", "PLANT-100", "100", "UPSERT");

        ProductOrderCommand cmd1 = translator.translate(v1, "ref-v1");
        assertThat(productOrderService.applyErp(cmd1)).isEqualTo(ProductOrderService.IngestOutcome.CREATED);
        // 重复投递（at-least-once）不得再建单
        assertThat(productOrderService.applyErp(cmd1)).isEqualTo(ProductOrderService.IngestOutcome.SKIPPED);
        // 乱序旧版本不得回退
        ProductOrderCommand stale = new ProductOrderCommand(
                OrderSource.ERP, "SAP", "PO-EXT-101", "1", 0L, null, "PRODUCT-100", null, null,
                new BigDecimal("50"), "EA", 5, null, null, null, "UPSERT", "ref-stale");
        assertThat(productOrderService.applyErp(stale)).isEqualTo(ProductOrderService.IngestOutcome.SKIPPED);
        // 新版本更新
        ProductOrderCommand v2 = new ProductOrderCommand(
                OrderSource.ERP, "SAP", "PO-EXT-101", "1", 2L, "新版本订单名", "PRODUCT-100", "V2", "6寸晶圆描述",
                new BigDecimal("120"), "EA", 5, null,
                LocalDateTime.parse("2026-12-01T08:00:00"), LocalDateTime.parse("2026-12-02T20:00:00"),
                "UPSERT", "ref-v2");
        assertThat(productOrderService.applyErp(v2)).isEqualTo(ProductOrderService.IngestOutcome.UPDATED);

        ProductOrder row = productOrderRepository
                .findByExternalSystemAndExternalOrderNoAndExternalLineNoAndDeletedFalse("SAP", "PO-EXT-101", "1")
                .orElseThrow();
        assertThat(row.getExternalVersion()).isEqualTo(2L);
        assertThat(row.getQtyOrdered()).isEqualByComparingTo("120");
        assertThat(row.getStatus()).isEqualTo(ProductOrderStatus.CONFIRMED);  // 裁决 B：自动确认
        // 新维护字段随 UPSERT 落库：名称/版本/描述/计划窗口
        assertThat(row.getOrderName()).isEqualTo("新版本订单名");
        assertThat(row.getProductVersion()).isEqualTo("V2");
        assertThat(row.getProductDescription()).isEqualTo("6寸晶圆描述");
        assertThat(row.getPlannedStartAt()).isEqualTo(LocalDateTime.parse("2026-12-01T08:00:00"));
        assertThat(row.getPlannedEndAt()).isEqualTo(LocalDateTime.parse("2026-12-02T20:00:00"));
    }

    @Test
    void localDraftIsEditableButErpOrderIsReadOnly() {
        ProductOrderCommand local = new ProductOrderCommand(
                OrderSource.LOCAL, null, null, null, null, "草稿名", "PRODUCT-100", "V1", "草稿描述",
                new BigDecimal("10"), "EA", 5, null, null, null, "UPSERT", null);
        ProductOrder created = productOrderService.createLocal(local);
        assertThat(created.getStatus()).isEqualTo(ProductOrderStatus.DRAFT);

        ProductOrderCommand edit = new ProductOrderCommand(
                OrderSource.LOCAL, null, null, null, null, "改名", "PRODUCT-100", "V2", "新描述",
                new BigDecimal("12"), "EA", 3, null, null, null, "UPSERT", null);
        ProductOrder updated = productOrderService.updateLocal(created.getOrderNo(), edit);
        assertThat(updated.getOrderName()).isEqualTo("改名");
        assertThat(updated.getProductVersion()).isEqualTo("V2");
        assertThat(updated.getQtyOrdered()).isEqualByComparingTo("12");

        // 确认后不再可编辑（执行事实）
        productOrderService.confirm(created.getOrderNo());
        assertThatThrownBy(() -> productOrderService.updateLocal(created.getOrderNo(), edit))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.order.statusInvalid"));

        // ERP 下发（自动确认）订单拒绝编辑
        seedMappings();
        ErpOrderMessage erp = message("PO-EXT-EDIT", "1L", "MAT-100", "PLANT-100", "10", "UPSERT");
        productOrderService.applyErp(translator.translate(erp, "ref-edit"));
        ProductOrder erpRow = productOrderRepository
                .findByExternalSystemAndExternalOrderNoAndExternalLineNoAndDeletedFalse("SAP", "PO-EXT-EDIT", "1")
                .orElseThrow();
        assertThatThrownBy(() -> productOrderService.updateLocal(erpRow.getOrderNo(), edit))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.order.erpReadonly"));
    }

    @Test
    void badPayloadGoesToInboxInsteadOfDomainTable() throws Exception {
        seedMappings();   // 映射先就位，才能验证 qty 非法这条翻译错误
        ErpOrderMessage bad = message("PO-EXT-102", "1L", "MAT-100", "PLANT-100", "-5", "UPSERT");
        IntegrationEvent event = IntegrationEvent.builder()
                .topic(ErpOrderIngestService.TOPIC)
                .type(ErpOrderIngestService.TYPE)
                .aggregateType(ErpOrderIngestService.AGGREGATE_TYPE)
                .aggregateId("SAP:PO-EXT-102:1")
                .version(1L)
                .payloadType(ErpOrderMessage.class.getName())
                .payload(objectMapper.writeValueAsString(bad))
                .headers(java.util.Map.of("sourceSystem", "SAP"))
                .build();

        assertThat(ingestService.process(event)).isFalse();
        assertThat(productOrderRepository.findByOrderNoAndDeletedFalse("PO-EXT-102")).isEmpty();
        ErpOrderInbox inbox = inboxRepository
                .findBySourceSystemAndExternalOrderNoAndExternalLineNoAndExternalVersionAndDeletedFalse(
                        "SAP", "PO-EXT-102", "1", 1L)
                .orElseThrow();
        assertThat(inbox.getStatus()).isEqualTo(ErpOrderInbox.STATUS_PENDING);
        assertThat(inbox.getErrorCode()).contains("invalidPayload");
    }

    @Test
    void workOrderQuantityIsConservedAndCompletionRollsUpToOrder() {
        seedMappings();
        assertThat(productOrderService.applyErp(
                translator.translate(message("PO-EXT-103", "1L", "MAT-100", "PLANT-100", "10", "UPSERT"), "ref-103")))
                .isEqualTo(ProductOrderService.IngestOutcome.CREATED);
        ProductOrder order = productOrderRepository
                .findByExternalSystemAndExternalOrderNoAndExternalLineNoAndDeletedFalse("SAP", "PO-EXT-103", "1")
                .orElseThrow();
        assertThat(order.getStatus()).isEqualTo(ProductOrderStatus.CONFIRMED);

        seedActiveFlow("FLOW-100");
        assertThatThrownBy(() -> workOrderService.create(order.getOrderNo(), "FLOW-100",
                new BigDecimal("11"), "SITE-CD", null, null, null, null, null))
                .isInstanceOf(com.cim.spring.support.web.BizException.class);

        WorkOrder wo = workOrderService.create(order.getOrderNo(), "FLOW-100",
                new BigDecimal("10"), "SITE-CD", null, null, null, null, null);
        assertThat(workOrderService.release(wo.getWorkOrderNo()).getStatus().name()).isEqualTo("RELEASED");

        // 收口联动：完工量是批次账的投影——全部批次终态后工单自动收口并回写订单
        Lot lot = new Lot();
        lot.setLotNo("LOT-ROLL-1");
        lot.setLotClass(LotClass.PRODUCT);
        lot.setLotType(com.cim.mes.server.order.domain.LotType.PRODUCTION);
        lot.setWorkOrderId(wo.getId());
        lot.setWorkOrderNo(wo.getWorkOrderNo());
        lot.setQty(new BigDecimal("10"));
        lot.setUom("EA");
        lot.setStatus(LotStatus.COMPLETED);
        lot.setQtyCompleted(new BigDecimal("8"));
        lot.setQtyScrapped(new BigDecimal("2"));
        lotRepository.save(lot);
        workOrderService.closeIfAllLotsTerminal(wo.getWorkOrderNo());
        assertThat(workOrderRepository.findByWorkOrderNoAndDeletedFalse(wo.getWorkOrderNo()).orElseThrow()
                .getStatus().name()).isEqualTo("COMPLETED");

        ProductOrder rolled = productOrderService.require(order.getOrderNo());
        assertThat(rolled.getQtyAssigned()).isEqualByComparingTo("10");
        assertThat(rolled.getQtyCompleted()).isEqualByComparingTo("8");
        assertThat(rolled.getQtyScrapped()).isEqualByComparingTo("2");
        assertThat(rolled.getStatus()).isEqualTo(ProductOrderStatus.COMPLETED);
    }

    @Test
    void workOrderScheduleMustStayInsideOrderPlannedWindow() {
        LocalDateTime poStart = LocalDateTime.parse("2026-12-10T08:00:00");
        LocalDateTime poEnd = LocalDateTime.parse("2026-12-12T18:00:00");
        ProductOrder order = localConfirmedOrder("10", poStart, poEnd);
        seedActiveFlow("FLOW-WINDOW");

        assertThatThrownBy(() -> workOrderService.create(order.getOrderNo(), "FLOW-WINDOW",
                BigDecimal.ONE, null, null, null, null, poStart.minusHours(1), poEnd))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.workOrder.windowOutOfRange"));
        assertThatThrownBy(() -> workOrderService.create(order.getOrderNo(), "FLOW-WINDOW",
                BigDecimal.ONE, null, null, null, null, poStart, poEnd.plusMinutes(1)))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.workOrder.windowOutOfRange"));
        assertThatThrownBy(() -> workOrderService.create(order.getOrderNo(), "FLOW-WINDOW",
                BigDecimal.ONE, null, null, null, null, poEnd, poStart))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.workOrder.windowInvalid"));

        WorkOrder ok = workOrderService.create(order.getOrderNo(), "FLOW-WINDOW",
                BigDecimal.ONE, null, null, null, null, poStart, poEnd);
        assertThat(ok.getScheduledStartAt()).isEqualTo(poStart);
        assertThat(ok.getScheduledEndAt()).isEqualTo(poEnd);

        // 订单没有计划窗口时，不允许排程（交期不是排程窗口）
        ProductOrder noWindow = localConfirmedOrder("10", null, null);
        assertThatThrownBy(() -> workOrderService.create(noWindow.getOrderNo(), "FLOW-WINDOW",
                BigDecimal.ONE, null, null, null, null, poStart, poEnd))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.workOrder.windowMissing"));
    }

    @Test
    void workOrderCancelReturnsAssignedQuantityAndReopensOrder() {
        ProductOrder order = localConfirmedOrder("10", null, null);
        seedActiveFlow("FLOW-CANCEL");
        WorkOrder first = workOrderService.create(order.getOrderNo(), "FLOW-CANCEL",
                new BigDecimal("6"), null, null, null, null, null, null);
        workOrderService.create(order.getOrderNo(), "FLOW-CANCEL",
                new BigDecimal("4"), null, null, null, null, null, null);
        assertThat(productOrderService.require(order.getOrderNo()).getQtyAssigned())
                .isEqualByComparingTo("10");
        assertThatThrownBy(() -> workOrderService.create(order.getOrderNo(), "FLOW-CANCEL",
                BigDecimal.ONE, null, null, null, null, null, null))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.order.qtyExceeded"));

        // 已发工但未完工的工单仍可撤销；撤销后占用数量退回订单
        workOrderService.release(first.getWorkOrderNo());
        WorkOrder cancelled = workOrderService.cancel(first.getWorkOrderNo());
        assertThat(cancelled.getStatus()).isEqualTo(WorkOrderStatus.CANCELLED);
        assertThat(cancelled.getQtyReleased()).isEqualByComparingTo("0");
        assertThat(productOrderService.require(order.getOrderNo()).getQtyAssigned())
                .isEqualByComparingTo("4");
        assertThatThrownBy(() -> workOrderService.cancel(first.getWorkOrderNo()))
                .isInstanceOf(com.cim.spring.support.web.BizException.class)
                .satisfies(e -> assertThat(((com.cim.spring.support.web.BizException) e).getI18nKey())
                        .isEqualTo("mes.biz.workOrder.cancelInvalid"));

        // 最后一张撤销后订单回到 CONFIRMED，可重新拆满 10
        workOrderService.cancel(workOrderService.listByOrder(order.getOrderNo()).stream()
                .filter(w -> w.getStatus() != WorkOrderStatus.CANCELLED)
                .findFirst().orElseThrow().getWorkOrderNo());
        ProductOrder reopened = productOrderService.require(order.getOrderNo());
        assertThat(reopened.getQtyAssigned()).isEqualByComparingTo("0");
        assertThat(reopened.getStatus()).isEqualTo(ProductOrderStatus.CONFIRMED);
        assertThat(workOrderService.create(order.getOrderNo(), "FLOW-CANCEL",
                new BigDecimal("10"), null, null, null, null, null, null).getQtyPlanned())
                .isEqualByComparingTo("10");
    }

    private ProductOrder localConfirmedOrder(String qty, LocalDateTime plannedStart, LocalDateTime plannedEnd) {
        ProductOrderCommand cmd = new ProductOrderCommand(
                OrderSource.LOCAL, null, null, null, null, "拆单测试", "PRODUCT-100", "V1", "测试描述",
                new BigDecimal(qty), "EA", 5, null, plannedStart, plannedEnd, "UPSERT", null);
        ProductOrder created = productOrderService.createLocal(cmd);
        productOrderService.confirm(created.getOrderNo());
        return productOrderService.require(created.getOrderNo());
    }

    private void seedMappings() {
        mappingRepository.save(mapping("PLANT", "PLANT-100", "SITE-CD", null));
        mappingRepository.save(mapping("MATERIAL", "MAT-100", "PRODUCT-100", "SITE-CD"));
        mappingRepository.save(mapping("MATERIAL", "MAT-100", "PRODUCT-GLOBAL", null)); // 站点覆盖应胜出
        mappingRepository.save(mapping("UOM", "EA", "EA", null));
    }

    private static ErpCodeMapping mapping(String type, String external, String internal, String site) {
        ErpCodeMapping row = new ErpCodeMapping();
        row.setMappingType(MappingType.valueOf(type));
        row.setExternalSystem("SAP");
        row.setExternalCode(external);
        row.setInternalCode(internal);
        row.setSiteCode(site);
        row.setEnabled(Boolean.TRUE);
        return row;
    }

    private void seedActiveFlow(String flowCode) {
        MesMdProjection flow = new MesMdProjection();
        flow.setReleaseId("rel-test");
        flow.setEntityId("mds-" + flowCode);
        flow.setEntityCode(flowCode);
        flow.setDomain("FLOW");
        flow.setState("ACTIVE");
        flow.setMdsVersion(1L);
        flow.setSyncedAt(LocalDateTime.now());
        projectionRepository.save(flow);
    }

    private static ErpOrderMessage message(String orderNo, String version, String material,
                                           String plant, String qty, String action) {
        return new ErpOrderMessage("SAP", orderNo, "1", Long.valueOf(version.replace("L", "")),
                "ERP订单-" + orderNo, material, "V1", "产品描述-" + material, plant,
                new BigDecimal(qty), "EA", "2026-12-31T00:00:00Z",
                "2026-12-30T08:00:00Z", "2026-12-31T18:00:00Z", null,
                action, "2026-12-02T00:00:00Z");
    }
}
