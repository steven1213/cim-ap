package com.cim.mes.server.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import com.cim.mes.server.carrier.CarrierStatus;
import com.cim.mes.server.carrier.MesCarrier;
import com.cim.mes.server.carrier.MesCarrierRepository;
import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotClass;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotStatus;
import com.cim.mes.server.order.domain.LotType;
import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrderCommand;
import com.cim.mes.server.order.domain.ProductOrderService;
import com.cim.mes.server.order.domain.WorkOrder;
import com.cim.mes.server.order.domain.WorkOrderRepository;
import com.cim.mes.server.order.domain.WorkOrderService;
import com.cim.mes.server.order.domain.WorkOrderStatus;
import com.cim.spring.support.web.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/**
 * 路线执行域验收（路线执行设计 §8.2）：图投影幂等、首步定位、四段事务闭环
 * （指针前移/良废分账/履历顺序）、holdPoint 自动 Hold（随事务落库）、
 * 校验链守门、Hold/Release 分权语义、WO 状态投影、线性形态守门。
 * MQ 未装配：图投影经 {@code MesFlowGraphProjectionService.apply()} 直落。
 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mes-execution-test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "cim.mq.enabled=false"
})
class MesExecutionServiceTest {

    @Autowired private MesExecutionService executionService;
    @Autowired private MesFlowGraphProjectionService projectionService;
    @Autowired private MesFlowStepRepository stepRepository;
    @Autowired private MesLotStepHistRepository histRepository;
    @Autowired private LotRepository lotRepository;
    @Autowired private WorkOrderRepository workOrderRepository;
    @Autowired private WorkOrderService workOrderService;
    @Autowired private MesEquipmentRepository equipmentRepository;
    @Autowired private MesEquipmentStateHistRepository equipmentHistRepository;
    @Autowired private MesCarrierRepository carrierRepository;
    @Autowired private ProductOrderService productOrderService;

    @BeforeEach
    void clean() {
        histRepository.deleteAll();
        stepRepository.deleteAll();
        lotRepository.deleteAll();
        workOrderRepository.deleteAll();
        // 设备执行域（V9）：TrackIn 校验链需要 SBY 设备投影；G1 用例独占 EQP-C
        // （trackIn 成功后不 trackOut，设备留 PRD——不复用）
        equipmentHistRepository.deleteAll();
        equipmentRepository.deleteAll();
        carrierRepository.deleteAll();
        seedEquipment("EQP-A", "SBY");
        seedEquipment("EQP-B", "SBY");
        seedEquipment("EQP-C", "SBY");
    }

    private void seedEquipment(String code, String stateCode) {
        MesEquipment e = new MesEquipment();
        e.setId("eqp-" + code);
        e.setEquipmentCode(code);
        e.setEquipmentName(code + "（测试）");
        e.setStateCode(stateCode);
        e.setState("ACTIVE");
        e.setMdsVersion(1L);
        e.setSyncedAt(java.time.LocalDateTime.now());
        equipmentRepository.save(e);
    }

    // ---------------------------------------------------------------- 图投影

    @Test
    void flowGraphProjectionIsIdempotentAndKeepsDisabledRows() {
        MesFlowGraphChangedPayload p = graph("FLOW-X1", step("s2", 3, "PROCESS", "OP-200", true));
        assertThat(projectionService.apply(p)).isEqualTo(MesFlowGraphProjectionService.Outcome.APPLIED);
        // 同版本重复投递：版本不可变语义直接跳过
        assertThat(projectionService.apply(p)).isEqualTo(MesFlowGraphProjectionService.Outcome.SKIPPED_DUPLICATE);
        // DISABLED：标记不删行（旧批仍需读图）
        assertThat(projectionService.apply(disabledGraph("FLOW-X1")))
                .isEqualTo(MesFlowGraphProjectionService.Outcome.MARKED_DISABLED);
        List<MesFlowStep> rows = stepRepository
                .findByFlowCodeAndFlowVersionAndDeletedFalseOrderByStepNoAsc("FLOW-X1", 1L);
        assertThat(rows).hasSize(4).allSatisfy(s -> assertThat(s.getFlowState()).isEqualTo("DISABLED"));
    }

    // ---------------------------------------------------------------- 闭环与守门

    @Test
    void moveInAutoPositionsFirstStepAndFullCycleAdvancesPointer() {
        seedGraph("FLOW-C1");
        Lot lot = seedLot("LOT-C1", "FLOW-C1", "10");
        String user = "tester";

        // 首步定位：首次事务自动取 step_no 最小的可执行步
        executionService.moveIn("LOT-C1", user, "OP-100");
        Lot afterMoveIn = lotRepository.findByLotNoAndDeletedFalse("LOT-C1").orElseThrow();
        assertThat(afterMoveIn.getCurrentOperationCode()).isEqualTo("OP-100");

        executionService.trackIn("LOT-C1", new MesExecutionService.TrackInReq("EQP-A", "CH-1", null, null, null), user);
        executionService.trackOut("LOT-C1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), new BigDecimal("1"), "破片", null, null, null), user);
        executionService.moveOut("LOT-C1", user);

        Lot after = lotRepository.findByLotNoAndDeletedFalse("LOT-C1").orElseThrow();
        assertThat(after.getCurrentOperationCode()).isEqualTo("OP-200"); // 指针前移
        assertThat(after.getQtyScrapped()).isEqualByComparingTo("1");    // 报废累计账
        assertThat(after.getStepState()).isEqualTo(StepState.IDLE.name());

        List<StepEventType> events = histRepository
                .findByLotNoAndDeletedFalseOrderByOccurredAtAscIdAsc("LOT-C1")
                .stream().map(MesLotStepHist::getEventType).toList();
        assertThat(events).containsSubsequence(
                StepEventType.MOVE_IN, StepEventType.TRACK_IN, StepEventType.TRACK_OUT, StepEventType.MOVE_OUT);
    }

    @Test
    void trackOutOnHoldPointAutoHoldsInSameTransaction() {
        // 独立图：OP-200 带 holdPoint（其余用例图不带，避免误触自动 Hold）
        projectionService.apply(graph("FLOW-H1", step("s2", 3, "PROCESS", "OP-200", true)));
        seedLot("LOT-H1", "FLOW-H1", "10");

        executionService.moveIn("LOT-H1", "u", null);
        executionService.trackIn("LOT-H1", new MesExecutionService.TrackInReq("EQP-A", null, null, null, null), "u");
        executionService.trackOut("LOT-H1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");
        executionService.moveOut("LOT-H1", "u");
        executionService.moveIn("LOT-H1", "u", null);
        executionService.trackIn("LOT-H1", new MesExecutionService.TrackInReq("EQP-B", null, null, null, null), "u");
        executionService.trackOut("LOT-H1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");

        Lot lot = lotRepository.findByLotNoAndDeletedFalse("LOT-H1").orElseThrow();
        assertThat(lot.getStatus()).isEqualTo(LotStatus.HOLD); // 步末点自动 Hold
        assertThat(lot.getHoldReason()).contains("holdPoint");

        List<StepEventType> events = histRepository
                .findByLotNoAndDeletedFalseOrderByOccurredAtAscIdAsc("LOT-H1")
                .stream().map(MesLotStepHist::getEventType).toList();
        assertThat(events).endsWith(StepEventType.TRACK_OUT, StepEventType.AUTO_HOLD);
    }

    @Test
    void validationChainGatesAllSteps() {
        seedGraph("FLOW-G1");
        seedLot("LOT-G1", "FLOW-G1", "10");

        // 未进站直接上机 → 守门
        assertThatThrownBy(() -> executionService.trackIn("LOT-G1",
                new MesExecutionService.TrackInReq("EQP-A", null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.moveInFirst");

        executionService.moveIn("LOT-G1", "u", null);

        // 上机缺设备 → 参数校验
        assertThatThrownBy(() -> executionService.trackIn("LOT-G1",
                new MesExecutionService.TrackInReq(null, null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.eqpRequired");

        executionService.trackIn("LOT-G1", new MesExecutionService.TrackInReq("EQP-C", null, null, null, null), "u");

        // 报废超量（累计报废 11 > 总量 10）→ 守门
        assertThatThrownBy(() -> executionService.trackOut("LOT-G1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), new BigDecimal("11"), "破片", null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.qtyExceeded");

        // 报废必须带原因 → 参数校验
        assertThatThrownBy(() -> executionService.trackOut("LOT-G1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), new BigDecimal("1"), null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.scrapReasonRequired");

        executionService.trackOut("LOT-G1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");

        // 未报工前不能出站已由 moveOut 前置（本步已有 TRACK_OUT → 允许）；跳报守门走非线性用例覆盖
        executionService.moveOut("LOT-G1", "u");
        // 错步 MOVE_IN（指针已在 OP-200，传 OP-100）→ 守门
        assertThatThrownBy(() -> executionService.moveIn("LOT-G1", "u", "OP-100"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.stepMismatch");
    }

    @Test
    void holdThenReleaseRestoresReleasedState() {
        seedGraph("FLOW-R1");
        seedLot("LOT-R1", "FLOW-R1", "10");

        executionService.hold("LOT-R1", "物料待检", "u1");
        Lot held = lotRepository.findByLotNoAndDeletedFalse("LOT-R1").orElseThrow();
        assertThat(held.getStatus()).isEqualTo(LotStatus.HOLD);

        // HOLD 态过站被守门
        assertThatThrownBy(() -> executionService.moveIn("LOT-R1", "u1", null))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.lotStatusInvalid");

        executionService.releaseHold("LOT-R1", "engineer");
        Lot released = lotRepository.findByLotNoAndDeletedFalse("LOT-R1").orElseThrow();
        assertThat(released.getStatus()).isEqualTo(LotStatus.RELEASED);
        assertThat(released.getHoldReason()).isNull();
    }

    @Test
    void completeRequiresReachingLastStep() {
        seedGraph("FLOW-P1");
        seedLot("LOT-P1", "FLOW-P1", "10");

        // 中途完工 → 守门（未到最后一步）
        executionService.moveIn("LOT-P1", "u", null);
        assertThatThrownBy(() -> executionService.complete("LOT-P1", "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.notLastStep");
    }

    @Test
    void completeSucceedsAfterAllQuantityHasDestination() {
        seedGraph("FLOW-P2");
        seedLot("LOT-P2", "FLOW-P2", "10");

        executionService.moveIn("LOT-P2", "u", null);
        executionService.trackIn("LOT-P2", new MesExecutionService.TrackInReq("EQP-A", null, null, null, null), "u");
        executionService.trackOut("LOT-P2", new MesExecutionService.TrackOutReq(
                new BigDecimal("7"), new BigDecimal("1"), "边缘崩边", null, null, null), "u");
        executionService.moveOut("LOT-P2", "u");
        executionService.moveIn("LOT-P2", "u", null);
        executionService.trackIn("LOT-P2", new MesExecutionService.TrackInReq("EQP-B", null, null, null, null), "u");
        executionService.trackOut("LOT-P2", new MesExecutionService.TrackOutReq(
                new BigDecimal("2"), null, null, null, null, null), "u");

        executionService.complete("LOT-P2", "u");
        Lot lot = lotRepository.findByLotNoAndDeletedFalse("LOT-P2").orElseThrow();
        assertThat(lot.getStatus()).isEqualTo(LotStatus.COMPLETED);
        assertThat(lot.getQtyCompleted()).isEqualByComparingTo("9");
        assertThat(lot.getQtyScrapped()).isEqualByComparingTo("1");

        List<StepEventType> events = histRepository
                .findByLotNoAndDeletedFalseOrderByOccurredAtAscIdAsc("LOT-P2")
                .stream().map(MesLotStepHist::getEventType).toList();
        assertThat(events).endsWith(StepEventType.COMPLETE);
    }

    @Test
    void nonlinearFlowGateRejectsMoveOut() {
        // START → PROCESS → DECISION（线性链断裂）→ P1 执行守门
        projectionService.apply(new MesFlowGraphChangedPayload(
                "evt-NL", "FLOW-NL", 1L, "ACTIVE", "非线性演示", null,
                List.of(
                        step("s0", 1, "START", null),
                        step("s1", 2, "PROCESS", "OP-100"),
                        step("s2", 3, "DECISION", "DEC-1"),
                        step("s3", 4, "PROCESS", "OP-200"),
                        step("s4", 5, "END", null)),
                List.of(), null));
        Lot lot = seedLot("LOT-NL", "FLOW-NL", "10");

        executionService.moveIn("LOT-NL", "u", null);
        executionService.trackIn("LOT-NL", new MesExecutionService.TrackInReq("EQP-A", null, null, null, null), "u");
        executionService.trackOut("LOT-NL", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");
        assertThatThrownBy(() -> executionService.moveOut("LOT-NL", "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.flowNotLinear");
        assertThat(lotRepository.findByLotNoAndDeletedFalse("LOT-NL").orElseThrow()
                .getCurrentOperationCode()).isEqualTo("OP-100"); // 指针未动
    }

    // ---------------------------------------------------------------- WO 投影

    @Test
    void workOrderRunningIsProjectedFromFirstLotRelease() {
        WorkOrder wo = new WorkOrder();
        wo.setId("wo-proj-1");
        wo.setWorkOrderNo("WO-PROJ-1");
        wo.setProductOrderId("po-proj-1");
        wo.setFlowCode("FLOW-PROJ");
        wo.setFlowVersion(1L);
        wo.setQtyPlanned(new BigDecimal("10"));
        wo.setStatus(WorkOrderStatus.RELEASED);
        workOrderRepository.save(wo);

        workOrderService.markRunningIfReleased("WO-PROJ-1");
        assertThat(workOrderRepository.findByWorkOrderNoAndDeletedFalse("WO-PROJ-1").orElseThrow()
                .getStatus()).isEqualTo(WorkOrderStatus.RUNNING);

        // 幂等：RUNNING 重复投影不动
        workOrderService.markRunningIfReleased("WO-PROJ-1");
        assertThat(workOrderRepository.findByWorkOrderNoAndDeletedFalse("WO-PROJ-1").orElseThrow()
                .getStatus()).isEqualTo(WorkOrderStatus.RUNNING);
    }

    // ---------------------------------------------------------------- 收口联动

    @Test
    void reportedStepBlocksReEntryUntilMoveOut() {
        seedGraph("FLOW-E1");
        seedLot("LOT-E1", "FLOW-E1", "10");
        executionService.moveIn("LOT-E1", "u", null);
        executionService.trackIn("LOT-E1", new MesExecutionService.TrackInReq("EQP-A", null, null, null, null), "u");
        executionService.trackOut("LOT-E1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");

        // 报工防重门：trackOut 后未出站，重进站/重上机都会重复报工——拒绝
        assertThatThrownBy(() -> executionService.moveIn("LOT-E1", "u", null))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.stepReported");
        assertThatThrownBy(() -> executionService.trackIn("LOT-E1",
                new MesExecutionService.TrackInReq("EQP-B", null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.stepReported");

        // 出站推进指针后恢复正常流转
        executionService.moveOut("LOT-E1", "u");
        executionService.moveIn("LOT-E1", "u", null);
        assertThat(lotRepository.findByLotNoAndDeletedFalse("LOT-E1").orElseThrow()
                .getCurrentOperationCode()).isEqualTo("OP-200");
    }

    @Test
    void completingLastLotClosesWorkOrderAndRollsUpToOrder() {
        // 收口联动（§A1）：完工量是批次账的投影——全部批次终态即工单自动收口并回写订单
        ProductOrderCommand poCmd = new ProductOrderCommand(
                OrderSource.LOCAL, null, null, null, null, "收口联动测试单", "PRODUCT-WO", "V1", null,
                new BigDecimal("10"), "EA", 5, null, null, null, "UPSERT", null);
        var po = productOrderService.createLocal(poCmd);
        productOrderService.confirm(po.getOrderNo());

        seedGraph("FLOW-W1");
        WorkOrder wo = new WorkOrder();
        wo.setId("wo-close-1");
        wo.setWorkOrderNo("WO-CLOSE-1");
        wo.setProductOrderId(po.getId());
        wo.setFlowCode("FLOW-W1");
        wo.setFlowVersion(1L);
        wo.setQtyPlanned(new BigDecimal("10"));
        wo.setQtyReleased(new BigDecimal("10"));
        wo.setStatus(WorkOrderStatus.RUNNING);
        workOrderRepository.save(wo);

        Lot lot = seedLot("LOT-W1", "FLOW-W1", "10");
        lot.setWorkOrderId("wo-close-1");
        lot.setWorkOrderNo("WO-CLOSE-1");
        lotRepository.save(lot);

        executionService.moveIn("LOT-W1", "u", null);
        executionService.trackIn("LOT-W1", new MesExecutionService.TrackInReq("EQP-A", null, null, null, null), "u");
        executionService.trackOut("LOT-W1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), new BigDecimal("1"), "破片", null, null, null), "u");
        executionService.moveOut("LOT-W1", "u");
        executionService.moveIn("LOT-W1", "u", null);
        executionService.trackIn("LOT-W1", new MesExecutionService.TrackInReq("EQP-B", null, null, null, null), "u");
        executionService.trackOut("LOT-W1", new MesExecutionService.TrackOutReq(
                new BigDecimal("9"), null, null, null, null, null), "u");
        executionService.complete("LOT-W1", "u");

        WorkOrder closed = workOrderRepository.findByWorkOrderNoAndDeletedFalse("WO-CLOSE-1").orElseThrow();
        assertThat(closed.getStatus()).isEqualTo(WorkOrderStatus.COMPLETED);
        assertThat(closed.getQtyCompleted()).isEqualByComparingTo("9");
        assertThat(closed.getQtyScrapped()).isEqualByComparingTo("1");
        // 订单汇总同事务回写：完工 9 + 报废 1 = 订单量 10 → 订单自动 COMPLETED
        assertThat(productOrderService.require(po.getOrderNo()).getStatus().name()).isEqualTo("COMPLETED");
    }

    @Test
    void completingLotAutoUnbindsCarrier() {
        // 收口联动（§A3）：批次完工后载具自动回 DIRTY 进清洗闭环，双侧账同步解指
        seedGraph("FLOW-U1");
        Lot uLot = seedLot("LOT-U1", "FLOW-U1", "10");
        uLot.setCarrierId("CAR-U1"); // seedLot 缺省指向 CAR-TEST-01（不存在），这里对齐真实绑定
        lotRepository.save(uLot);
        MesCarrier carrier = new MesCarrier();
        carrier.setId("car-u1");
        carrier.setCarrierNo("CAR-U1");
        carrier.setSpecCode("SPEC-U");
        carrier.setStatus(CarrierStatus.IN_USE);
        carrier.setCleanCount(0);
        carrier.setUseCount(1);
        carrier.setUsageMinutes(0);
        carrier.setBoundAt(java.time.LocalDateTime.now());
        carrier.setCurrentLotNo("LOT-U1");
        carrierRepository.save(carrier);

        executionService.moveIn("LOT-U1", "u", null);
        executionService.trackIn("LOT-U1", new MesExecutionService.TrackInReq("EQP-A", null, null, null, null), "u");
        executionService.trackOut("LOT-U1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");
        executionService.moveOut("LOT-U1", "u");
        executionService.moveIn("LOT-U1", "u", null);
        executionService.trackIn("LOT-U1", new MesExecutionService.TrackInReq("EQP-B", null, null, null, null), "u");
        executionService.trackOut("LOT-U1", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");
        executionService.complete("LOT-U1", "u");

        MesCarrier after = carrierRepository.findByCarrierNoAndDeletedFalse("CAR-U1").orElseThrow();
        assertThat(after.getStatus()).isEqualTo(CarrierStatus.DIRTY);
        assertThat(after.getCurrentLotNo()).isNull();
        assertThat(lotRepository.findByLotNoAndDeletedFalse("LOT-U1").orElseThrow().getCarrierId()).isNull();
    }

    // ---------------------------------------------------------------- 造数

    private MesFlowGraphChangedPayload.StepPayload step(String id, int no, String type, String opCode) {
        return step(id, no, type, opCode, false);
    }

    private MesFlowGraphChangedPayload.StepPayload step(String id, int no, String type,
                                                        String opCode, boolean holdPoint) {
        return new MesFlowGraphChangedPayload.StepPayload(
                id, no, type, opCode, opCode, opCode,
                opCode == null ? null : "RC-STD", opCode == null ? null : "EQP-T", holdPoint, null, null);
    }

    /** 两步线性图模板：START → OP-100 → third → END。 */
    private MesFlowGraphChangedPayload graph(String flowCode, MesFlowGraphChangedPayload.StepPayload third) {
        return new MesFlowGraphChangedPayload(
                "evt-" + flowCode, flowCode, 1L, "ACTIVE", "演示路线", null,
                List.of(
                        step("s0", 1, "START", null),
                        step("s1", 2, "PROCESS", "OP-100"),
                        third,
                        step("s4", 4, "END", null)),
                List.of(), null);
    }

    /** 默认演示图：OP-100 → OP-200（无 holdPoint）→ END。 */
    private void seedGraph(String flowCode) {
        projectionService.apply(graph(flowCode, step("s2", 3, "PROCESS", "OP-200")));
    }

    private MesFlowGraphChangedPayload disabledGraph(String flowCode) {
        return new MesFlowGraphChangedPayload("evt-" + flowCode + "-off", flowCode, 1L,
                "DISABLED", null, null, List.of(), List.of(), null);
    }

    private Lot seedLot(String lotNo, String flowCode, String qty) {
        Lot lot = new Lot();
        lot.setLotNo(lotNo);
        lot.setLotClass(LotClass.PRODUCT);
        lot.setLotType(LotType.PRODUCTION);
        lot.setQty(new BigDecimal(qty));
        lot.setUom("EA");
        lot.setStatus(LotStatus.RELEASED);
        lot.setFlowCode(flowCode);
        lot.setFlowVersion(1L);
        lot.setCarrierId("CAR-TEST-01");
        lot.setStepState(StepState.IDLE.name());
        return lotRepository.save(lot);
    }
}
