package com.cim.mes.server.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotClass;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotStatus;
import com.cim.mes.server.order.domain.LotType;
import com.cim.spring.support.web.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/**
 * 设备执行域验收（设备执行域设计 §5.2）：投影幂等（三保险）、TrackIn 设备校验链
 * 四守门（存在/停用/非 SBY/互斥）、状态自动联动（TrackIn SBY→PRD、TrackOut PRD→SBY）
 * 与履历顺序（INIT/TRACK_IN/TRACK_OUT/PROJECTION）、MDS 人工修正覆盖。
 * MQ 未装配：投影经 {@code MesEquipmentProjectionService.apply()} 直落。
 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mes-equipment-test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "cim.mq.enabled=false"
})
class MesEquipmentExecutionTest {

    @Autowired private MesEquipmentProjectionService projectionService;
    @Autowired private MesEquipmentRepository equipmentRepository;
    @Autowired private MesEquipmentStateHistRepository equipmentHistRepository;
    @Autowired private MesFlowGraphProjectionService flowProjectionService;
    @Autowired private MesExecutionService executionService;
    @Autowired private LotRepository lotRepository;

    @BeforeEach
    void clean() {
        equipmentHistRepository.deleteAll();
        equipmentRepository.deleteAll();
        lotRepository.deleteAll();
    }

    // ---------------------------------------------------------------- 投影幂等

    @Test
    void projectionIsIdempotentWithMonotonicVersionGate() {
        MesEquipmentChangedPayload v1 = payload("EQP-X1", "SBY", 1L, "ACTIVE");
        assertThat(projectionService.apply(v1)).isEqualTo(MesEquipmentProjectionService.Outcome.APPLIED);
        // 同版本重放 → 跳过
        assertThat(projectionService.apply(v1))
                .isEqualTo(MesEquipmentProjectionService.Outcome.SKIPPED_DUPLICATE);
        // 乱序旧版本 → 跳过
        assertThat(projectionService.apply(payload("EQP-X1", "SBY", 1L, "ACTIVE")
                .equals(v1) ? new MesEquipmentChangedPayload("evt-stale", "EQP-X1", "清洗机",
                        "WET", "6", null, null, "SBY", 0L, "ACTIVE", null)
                : v1)).isEqualTo(MesEquipmentProjectionService.Outcome.SKIPPED_STALE);

        // 状态变化（MDS 人工修正 SBY→UDT）→ 覆盖 + 履历 PROJECTION
        assertThat(projectionService.apply(new MesEquipmentChangedPayload(
                "evt-v2", "EQP-X1", "清洗机", "WET", "6", null, null,
                "UDT", 2L, "ACTIVE", null)))
                .isEqualTo(MesEquipmentProjectionService.Outcome.UPDATED);
        MesEquipment eqp = equipmentRepository.findByEquipmentCodeAndDeletedFalse("EQP-X1").orElseThrow();
        assertThat(eqp.getStateCode()).isEqualTo("UDT");

        List<String> sources = equipmentHistRepository
                .findByEquipmentCodeAndDeletedFalseOrderByOccurredAtAscIdAsc("EQP-X1")
                .stream().map(MesEquipmentStateHist::getSource).toList();
        assertThat(sources).containsExactly("INIT", "PROJECTION");
    }

    @Test
    void disabledProjectionKeepsRowAndBlocksTrackIn() {
        assertThat(projectionService.apply(payload("EQP-X2", "SBY", 1L, "ACTIVE")))
                .isEqualTo(MesEquipmentProjectionService.Outcome.APPLIED);
        assertThat(projectionService.apply(payload("EQP-X2", "SBY", 2L, "DISABLED")))
                .isEqualTo(MesEquipmentProjectionService.Outcome.MARKED_DISABLED);
        // 不删行
        assertThat(equipmentRepository.findByEquipmentCodeAndDeletedFalse("EQP-X2")).isPresent();

        seedGraph("FLOW-E2");
        seedLot("LOT-E2", "FLOW-E2");
        executionService.moveIn("LOT-E2", "u", null);
        assertThatThrownBy(() -> executionService.trackIn("LOT-E2",
                new MesExecutionService.TrackInReq("EQP-X2", null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.eqpDisabled");
    }

    // ---------------------------------------------------------------- TrackIn 校验链

    @Test
    void trackInGatesOnEquipmentExistenceAndState() {
        seedGraph("FLOW-E3");
        seedLot("LOT-E3", "FLOW-E3");
        executionService.moveIn("LOT-E3", "u", null);

        // 不存在 → 守门
        assertThatThrownBy(() -> executionService.trackIn("LOT-E3",
                new MesExecutionService.TrackInReq("EQP-GHOST", null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.eqpNotFound");

        // 非 SBY → 守门（报当前态）
        projectionService.apply(payload("EQP-BUSY", "PRD", 1L, "ACTIVE"));
        assertThatThrownBy(() -> executionService.trackIn("LOT-E3",
                new MesExecutionService.TrackInReq("EQP-BUSY", null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.eqpNotStandby");
    }

    @Test
    void trackInMutualExclusionBlocksSecondLotOnSameEquipment() {
        seedGraph("FLOW-E4");
        seedLot("LOT-E4", "FLOW-E4");
        seedLot("LOT-E4B", "FLOW-E4");
        projectionService.apply(payload("EQP-SHARED", "SBY", 1L, "ACTIVE"));

        executionService.moveIn("LOT-E4", "u", null);
        executionService.trackIn("LOT-E4",
                new MesExecutionService.TrackInReq("EQP-SHARED", null, null, null, null), "u");
        // 设备已 PRD + 履历 TRACK_IN（随同一事务）
        assertThat(equipmentRepository.findByEquipmentCodeAndDeletedFalse("EQP-SHARED")
                .orElseThrow().getStateCode()).isEqualTo("PRD");

        // 人工修正场景：MDS 把 PRD 改回 SBY（主数据级覆盖，占用账不受影响）
        projectionService.apply(payload("EQP-SHARED", "SBY", 2L, "ACTIVE"));

        // 第二批同设备 → 互斥守门（SBY 门已过，占用账仍记录 LOT-E4 在机）
        executionService.moveIn("LOT-E4B", "u", null);
        assertThatThrownBy(() -> executionService.trackIn("LOT-E4B",
                new MesExecutionService.TrackInReq("EQP-SHARED", null, null, null, null), "u"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getI18nKey())
                .isEqualTo("mes.biz.execution.eqpOccupied");
    }

    // ---------------------------------------------------------------- 状态自动联动

    @Test
    void trackInTrackOutDriveEquipmentStateAndHistory() {
        seedGraph("FLOW-E5");
        seedLot("LOT-E5", "FLOW-E5");
        projectionService.apply(payload("EQP-CYCLE", "SBY", 1L, "ACTIVE"));

        executionService.moveIn("LOT-E5", "u", null);
        executionService.trackIn("LOT-E5",
                new MesExecutionService.TrackInReq("EQP-CYCLE", null, null, null, null), "u");
        assertThat(equipmentRepository.findByEquipmentCodeAndDeletedFalse("EQP-CYCLE")
                .orElseThrow().getStateCode()).isEqualTo("PRD");

        executionService.trackOut("LOT-E5", new MesExecutionService.TrackOutReq(
                new BigDecimal("10"), null, null, null, null, null), "u");
        MesEquipment eqp = equipmentRepository.findByEquipmentCodeAndDeletedFalse("EQP-CYCLE")
                .orElseThrow();
        assertThat(eqp.getStateCode()).isEqualTo("SBY"); // TrackOut 自动回待机

        List<String> sources = equipmentHistRepository
                .findByEquipmentCodeAndDeletedFalseOrderByOccurredAtAscIdAsc("EQP-CYCLE")
                .stream().map(MesEquipmentStateHist::getSource).toList();
        assertThat(sources).containsExactly("INIT", "TRACK_IN", "TRACK_OUT");
    }

    // ---------------------------------------------------------------- 造数

    private MesEquipmentChangedPayload payload(String code, String stateCode, long version, String state) {
        return new MesEquipmentChangedPayload("evt-" + code + "-" + version, code,
                code + "（演示）", "WET", "6", null, null, stateCode, version, state, null);
    }

    private void seedGraph(String flowCode) {
        flowProjectionService.apply(new MesFlowGraphChangedPayload(
                "evt-" + flowCode, flowCode, 1L, "ACTIVE", "测试路线", null,
                List.of(
                        new MesFlowGraphChangedPayload.StepPayload("s0", 1, "START", null, null,
                                null, null, null, false, null, null),
                        new MesFlowGraphChangedPayload.StepPayload("s1", 2, "PROCESS", "OP-100",
                                "OP-100", "OP-100", "RC-STD", "EQP-T", false, null, null),
                        new MesFlowGraphChangedPayload.StepPayload("s2", 3, "END", null, null,
                                null, null, null, false, null, null)),
                List.of(), null));
    }

    private void seedLot(String lotNo, String flowCode) {
        Lot lot = new Lot();
        lot.setLotNo(lotNo);
        lot.setLotClass(LotClass.PRODUCT);
        lot.setLotType(LotType.PRODUCTION);
        lot.setQty(new BigDecimal("10"));
        lot.setUom("EA");
        lot.setStatus(LotStatus.RELEASED);
        lot.setFlowCode(flowCode);
        lot.setFlowVersion(1L);
        lot.setCarrierId("CAR-TEST-01");
        lot.setStepState(StepState.IDLE.name());
        lotRepository.save(lot);
    }
}
