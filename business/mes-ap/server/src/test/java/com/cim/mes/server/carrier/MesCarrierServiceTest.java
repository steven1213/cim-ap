package com.cim.mes.server.carrier;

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
 * 载具域验收（载具管理设计 v2 §9）：批量创建编号连续无重、绑定解绑清洗闭环
 * （状态机/计数复位/履历只追加）、阈值双重触发（绑定被拒+置脏 / 清洗后 HOLD）、
 * 报废终态与守门。MQ 未装配（cim.mq.enabled=false）：规格投影经
 * {@code MesCarrierSpecProjectionService.apply()} 直落，等价真实事件语义。
 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mes-carrier-test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "cim.mq.enabled=false"
})
class MesCarrierServiceTest {

    @Autowired private MesCarrierService carrierService;
    @Autowired private MesCarrierRepository carrierRepository;
    @Autowired private MesCarrierEventRepository eventRepository;
    @Autowired private MesCarrierSpecRepository specRepository;
    @Autowired private MesCarrierSpecProjectionService projectionService;
    @Autowired private LotRepository lotRepository;

    @BeforeEach
    void clean() {
        eventRepository.deleteAll();
        carrierRepository.deleteAll();
        specRepository.deleteAll();
        lotRepository.deleteAll();
    }

    // ---------------------------------------------------------------- 投影

    @Test
    void projectionIsIdempotentAndMonotonic() {
        MesCarrierSpecChangedPayload p = payload("C25-6IN", 1L, "ACTIVE");
        assertThat(projectionService.apply(p)).isEqualTo(MesCarrierSpecProjectionService.Outcome.APPLIED);
        assertThat(projectionService.apply(p)).isEqualTo(MesCarrierSpecProjectionService.Outcome.SKIPPED_DUPLICATE);
        assertThat(projectionService.apply(payload("C25-6IN", 1L, "DISABLED")))
                .isEqualTo(MesCarrierSpecProjectionService.Outcome.SKIPPED_DUPLICATE);
        assertThat(projectionService.apply(payload("C25-6IN", 2L, "DISABLED")))
                .isEqualTo(MesCarrierSpecProjectionService.Outcome.UPDATED);
        // 乱序回退被单调门挡住
        assertThat(projectionService.apply(payload("C25-6IN", 1L, "ACTIVE")))
                .isEqualTo(MesCarrierSpecProjectionService.Outcome.SKIPPED_STALE);
        assertThat(specRepository.findBySpecCodeAndDeletedFalse("C25-6IN").orElseThrow().getState())
                .isEqualTo("DISABLED");
    }

    // ---------------------------------------------------------------- 批量创建

    @Test
    void batchCreateGeneratesContinuousUniqueNumbersAndEvents() {
        projectionService.apply(payload("C25-6IN", 1L, "ACTIVE"));

        List<MesCarrierService.CarrierView> first = carrierService.batchCreate(
                new MesCarrierService.BatchCreateReq("C25-6IN", 3, null));
        assertThat(first).extracting(MesCarrierService.CarrierView::carrierNo)
                .containsExactly("CAR-C25-6IN-00001", "CAR-C25-6IN-00002", "CAR-C25-6IN-00003");
        assertThat(first).allSatisfy(v -> {
            assertThat(v.status()).isEqualTo("AVAILABLE");
            assertThat(v.cleanCount()).isZero();
        });

        // 第二批从最大流水 +1 续号
        List<MesCarrierService.CarrierView> second = carrierService.batchCreate(
                new MesCarrierService.BatchCreateReq("C25-6IN", 2, null));
        assertThat(second).extracting(MesCarrierService.CarrierView::carrierNo)
                .containsExactly("CAR-C25-6IN-00004", "CAR-C25-6IN-00005");

        // 履历只追加：CREATE × 5
        List<MesCarrierEvent> events = eventRepository
                .findByCarrierNoAndDeletedFalseOrderByOccurredAtAscIdAsc("CAR-C25-6IN-00001");
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getEventType()).isEqualTo(CarrierEventType.CREATE);

        // 守门：超上限 / 非法数量 / 规格停用
        assertThatThrownBy(() -> carrierService.batchCreate(
                new MesCarrierService.BatchCreateReq("C25-6IN", MesCarrierService.BATCH_MAX + 1, null)))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.batchTooMany"));
        assertThatThrownBy(() -> carrierService.batchCreate(
                new MesCarrierService.BatchCreateReq("C25-6IN", 0, null)))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.batchInvalid"));
        projectionService.apply(payload("C25-6IN", 5L, "DISABLED"));
        assertThatThrownBy(() -> carrierService.batchCreate(
                new MesCarrierService.BatchCreateReq("C25-6IN", 1, null)))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.specDisabled"));
    }

    // ---------------------------------------------------------------- 绑定解绑清洗闭环

    @Test
    void bindUnbindCleanCycleKeepsCountersAndHistory() {
        projectionService.apply(payload("C25-6IN", 1L, "ACTIVE"));
        carrierService.batchCreate(new MesCarrierService.BatchCreateReq("C25-6IN", 1, null));
        String carrierNo = "CAR-C25-6IN-00001";

        // 容量守门：Lot 数量 > 槽数 25
        Lot big = lot("LOT-BIG", "30");
        assertThatThrownBy(() -> carrierService.bind(carrierNo, new MesCarrierService.BindReq("LOT-BIG")))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.qtyExceeded"));

        // 正常绑定：双侧互指 + use_count=1
        Lot lot = lot("LOT-A", "5");
        MesCarrierService.CarrierView bound = carrierService.bind(carrierNo,
                new MesCarrierService.BindReq("LOT-A")).view();
        assertThat(bound.status()).isEqualTo("IN_USE");
        assertThat(bound.useCount()).isEqualTo(1);
        assertThat(lotRepository.findByLotNoAndDeletedFalse("LOT-A").orElseThrow().getCarrierId())
                .isEqualTo(carrierNo);
        assertThat(carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo).orElseThrow().getCurrentLotNo())
                .isEqualTo("LOT-A");

        // 解绑：用过必脏 + 双侧清引用
        MesCarrierService.CarrierView unbound = carrierService.unbind(carrierNo);
        assertThat(unbound.status()).isEqualTo("DIRTY");
        assertThat(unbound.currentLotNo()).isNull();
        assertThat(lotRepository.findByLotNoAndDeletedFalse("LOT-A").orElseThrow().getCarrierId()).isNull();

        // 清洗闭环：复位本周期计数、累计清洗次数
        assertThat(carrierService.cleanStart(carrierNo).status()).isEqualTo("IN_CLEANING");
        MesCarrierService.CarrierView cleaned = carrierService.cleanDone(carrierNo);
        assertThat(cleaned.status()).isEqualTo("AVAILABLE");
        assertThat(cleaned.cleanCount()).isEqualTo(1);
        assertThat(cleaned.useCount()).isZero();
        assertThat(cleaned.usageMinutes()).isZero();

        // 履历只追加且顺序完整：CREATE → BIND → UNBIND → CLEAN_START → CLEAN_DONE
        List<CarrierEventType> types = eventRepository
                .findByCarrierNoAndDeletedFalseOrderByOccurredAtAscIdAsc(carrierNo)
                .stream().map(MesCarrierEvent::getEventType).toList();
        assertThat(types).containsExactly(CarrierEventType.CREATE, CarrierEventType.BIND,
                CarrierEventType.UNBIND, CarrierEventType.CLEAN_START, CarrierEventType.CLEAN_DONE);
    }

    // ---------------------------------------------------------------- 阈值触发

    @Test
    void bindCountThresholdRejectsBindAndMarksDirty() {
        projectionService.apply(payload("C25-6IN", 1L, "ACTIVE"));
        carrierService.batchCreate(new MesCarrierService.BatchCreateReq("C25-6IN", 1, null));
        String carrierNo = "CAR-C25-6IN-00001";
        lot("LOT-B1", "5");

        // 伪造本周期计数已达次数上限（20）→ 绑定被拒 + 置 DIRTY + THRESHOLD_ALERT。
        // 拒绝以结果承载（非异常）：置脏/告警必须随事务落库，抛异常会一并回滚。
        MesCarrier carrier = carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo).orElseThrow();
        carrier.setUseCount(20);
        carrierRepository.save(carrier);

        MesCarrierService.BindResult rejected = carrierService.bind(carrierNo,
                new MesCarrierService.BindReq("LOT-B1"));
        assertThat(rejected.rejectedReason()).isEqualTo("绑定次数上限");
        assertThat(rejected.view().status()).isEqualTo("DIRTY");
        assertThat(rejected.view().currentLotNo()).isNull();
        assertThat(lotRepository.findByLotNoAndDeletedFalse("LOT-B1").orElseThrow().getCarrierId()).isNull();
        MesCarrier after = carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(CarrierStatus.DIRTY);
        assertThat(eventRepository.findByCarrierNoAndDeletedFalseOrderByOccurredAtAscIdAsc(carrierNo))
                .extracting(MesCarrierEvent::getEventType)
                .contains(CarrierEventType.THRESHOLD_ALERT);
    }

    @Test
    void usageTimeThresholdAlsoBlocksBind() {
        projectionService.apply(payload("C25-6IN", 1L, "ACTIVE"));
        carrierService.batchCreate(new MesCarrierService.BatchCreateReq("C25-6IN", 1, null));
        String carrierNo = "CAR-C25-6IN-00001";
        lot("LOT-B2", "5");

        MesCarrier carrier = carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo).orElseThrow();
        carrier.setUsageMinutes(2400); // 时长上限（分钟）已达
        carrierRepository.save(carrier);

        MesCarrierService.BindResult rejected = carrierService.bind(carrierNo,
                new MesCarrierService.BindReq("LOT-B2"));
        assertThat(rejected.rejectedReason()).isEqualTo("使用时长上限");
        assertThat(carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo).orElseThrow().getStatus())
                .isEqualTo(CarrierStatus.DIRTY);
    }

    @Test
    void cleanLimitForcesHoldAfterCleaning() {
        projectionService.apply(payload("C25-6IN", 1L, "ACTIVE"));
        carrierService.batchCreate(new MesCarrierService.BatchCreateReq("C25-6IN", 1, null));
        String carrierNo = "CAR-C25-6IN-00001";

        // 伪造累计清洗 49 次 + 清洗中 → cleanDone 到 50 触发清洗上限 → HOLD + 告警
        MesCarrier carrier = carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo).orElseThrow();
        carrier.setCleanCount(49);
        carrier.setStatus(CarrierStatus.IN_CLEANING);
        carrierRepository.save(carrier);

        MesCarrierService.CarrierView done = carrierService.cleanDone(carrierNo);
        assertThat(done.status()).isEqualTo("HOLD");
        assertThat(done.cleanCount()).isEqualTo(50);
        assertThat(done.useCount()).isZero();
        assertThat(done.holdReason()).contains("清洗上限");
        assertThat(eventRepository.findByCarrierNoAndDeletedFalseOrderByOccurredAtAscIdAsc(carrierNo))
                .extracting(MesCarrierEvent::getEventType)
                .containsSubsequence(CarrierEventType.THRESHOLD_ALERT, CarrierEventType.CLEAN_DONE);
    }

    // ---------------------------------------------------------------- 停用 / 恢复 / 报废

    @Test
    void holdReleaseScrapGuards() {
        projectionService.apply(payload("C25-6IN", 1L, "ACTIVE"));
        carrierService.batchCreate(new MesCarrierService.BatchCreateReq("C25-6IN", 1, null));
        String carrierNo = "CAR-C25-6IN-00001";

        assertThat(carrierService.hold(carrierNo, new MesCarrierService.ReasonReq("密封圈老化")).status())
                .isEqualTo("HOLD");
        assertThat(carrierService.release(carrierNo).status()).isEqualTo("AVAILABLE");
        assertThatThrownBy(() -> carrierService.release(carrierNo))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.releaseNotAllowed"));

        // 报废必须带原因；终态不可再操作
        assertThatThrownBy(() -> carrierService.scrap(carrierNo, new MesCarrierService.ReasonReq(" ")))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.scrapReasonRequired"));
        assertThat(carrierService.scrap(carrierNo, new MesCarrierService.ReasonReq("结构损伤")).status())
                .isEqualTo("SCRAPPED");
        assertThatThrownBy(() -> carrierService.scrap(carrierNo, new MesCarrierService.ReasonReq("再废")))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.alreadyScrapped"));
        assertThatThrownBy(() -> carrierService.bind(carrierNo, new MesCarrierService.BindReq(lotNo())))
                .isInstanceOfSatisfying(BizException.class, e -> assertThat(e.getI18nKey())
                        .isEqualTo("mes.biz.carrier.bindNotAllowed"));
    }

    // ---------------------------------------------------------------- 内部

    private String lotNo() {
        Lot lot = lot("LOT-" + System.nanoTime(), "1");
        return lot.getLotNo();
    }

    private Lot lot(String lotNo, String qty) {
        Lot lot = new Lot();
        lot.setLotNo(lotNo);
        lot.setLotClass(LotClass.PRODUCT);
        lot.setLotType(LotType.PRODUCTION);
        lot.setQty(new BigDecimal(qty));
        lot.setUom("EA");
        lot.setStatus(LotStatus.RELEASED);
        return lotRepository.save(lot);
    }

    private MesCarrierSpecChangedPayload payload(String specCode, long version, String state) {
        return new MesCarrierSpecChangedPayload("evt-" + specCode + "-" + version, specCode,
                "6 寸 25 片标准花篮", "CASSETTE", "6", 25, 50, 20, 2400, version, state, null);
    }
}
