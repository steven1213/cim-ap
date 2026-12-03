package com.cim.mes.server.carrier;

import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

/**
 * 载具演示种子（V7）——规格投影兜底 + 20 台实例覆盖各状态，幂等 ensure。
 *
 * <p><b>规格投影</b>：生产环境由 MDS 的 {@code mds.carrier.spec.changed} 事件经 outbox
 * 推送真实规格（MQ 开启时）；本地 dev / MQ 未装配时由本种子经
 * {@code MesCarrierSpecProjectionService.apply()} 兜底落表——复用同样的
 * spec_code 唯一键与版本单调门，不绕过消费逻辑（真实事件版本更高时种子值被跳过）。</p>
 *
 * <p><b>实例</b>：20 台（16 台 6 寸 25 片花篮 + 4 台光罩盒）覆盖
 * AVAILABLE/DIRTY/IN_CLEANING/HOLD/IN_USE 各状态与计数形态；IN_USE 绑定演示批次
 * （缺演示批次时降级为 AVAILABLE，不阻断）。</p>
 */
public final class MesCarrierDemoSeed {

    private MesCarrierDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        /** 演示规格定义（与 MDS CarrierSpecDemoSeed 同码，真实事件优先）。 */
        record SpecDef(String code, String name, String type, String size,
                       Integer capacity, Integer cleanLimit, Integer useCountLimit,
                       Integer usageTimeLimitMinutes) {}

        static final List<SpecDef> SPECS = List.of(
                new SpecDef("C25-6IN", "6 寸 25 片标准花篮", "CASSETTE", "6", 25, 50, 20, 2400),
                new SpecDef("RC-6IN", "6 寸光罩盒", "RETICLE_BOX", "6", 2, null, null, null));

        private final MesCarrierSpecProjectionService projectionService;
        private final MesCarrierSpecRepository specRepository;
        private final MesCarrierRepository carrierRepository;
        private final MesCarrierEventRecorder eventRecorder;
        private final LotRepository lotRepository;
        private final IdGenerator idGenerator;

        @Override
        public String id() {
            return "mes-carrier-demo";
        }

        @Override
        public java.util.Set<String> dependsOn() {
            return java.util.Set.of("mes-lot-demo");
        }

        @Override
        public void seed() {
            int specs = ensureSpecProjections();
            int carriers = ensureCarriers();
            if (specs + carriers > 0) {
                log.info("[mes-carrier-demo] 演示种子完成：+{} 条规格投影 / +{} 台实例", specs, carriers);
            }
        }

        /** 规格投影兜底（版本 1；真实 MDS 事件版本更高时被单调门跳过）。 */
        private int ensureSpecProjections() {
            int n = 0;
            for (SpecDef d : SPECS) {
                if (specRepository.findBySpecCodeAndDeletedFalse(d.code()).isPresent()) {
                    continue;
                }
                try {
                    projectionService.apply(new MesCarrierSpecChangedPayload(
                            "mes-demo-carrier-spec-" + d.code(), d.code(), d.name(), d.type(), d.size(),
                            d.capacity(), d.cleanLimit(), d.useCountLimit(), d.usageTimeLimitMinutes(),
                            1L, MesCarrierSpecProjectionService.STATE_ACTIVE, null));
                    n++;
                } catch (Exception e) {
                    log.warn("[mes-carrier-demo] 规格投影种子跳过 {}: {}", d.code(), e.getMessage());
                }
            }
            return n;
        }

        /** 20 台实例（各状态覆盖）；实例号 {CAR-}{spec}-{5位流水}。 */
        private int ensureCarriers() {
            int n = 0;
            n += ensureSpecInstances("C25-6IN", 16);
            n += ensureSpecInstances("RC-6IN", 4);
            return n;
        }

        private int ensureSpecInstances(String specCode, int total) {
            if (carrierRepository.search(specCode, null, null).size() >= total) {
                return 0; // 幂等：该规格实例已种足
            }
            int n = 0;
            for (int i = 1; i <= total; i++) {
                String carrierNo = "CAR-%s-%05d".formatted(specCode, i);
                if (carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo).isPresent()) {
                    continue;
                }
                MesCarrier c = new MesCarrier();
                c.setId(idGenerator.nextId());
                c.setCarrierNo(carrierNo);
                c.setSpecCode(specCode);
                // 状态分布（C25-6IN 16 台）：8 AVAILABLE / 3 DIRTY / 2 IN_CLEANING /
                // 2 HOLD（1 台达清洗上限形态）/ 1 IN_USE（缺演示批次时降级 AVAILABLE）；
                // RC-6IN 4 台：3 AVAILABLE / 1 HOLD
                if (specCode.equals("RC-6IN")) {
                    if (i == 4) {
                        applyState(c, CarrierStatus.HOLD, 30, 4, 300, "人工停用（外观损伤）");
                    } else {
                        applyState(c, CarrierStatus.AVAILABLE, i - 1, 0, 0, null);
                    }
                } else if (i <= 8) {
                    applyState(c, CarrierStatus.AVAILABLE, i - 1, 0, 0, null);
                } else if (i <= 11) {
                    applyState(c, CarrierStatus.DIRTY, 8, 3, 180, null);
                } else if (i <= 13) {
                    applyState(c, CarrierStatus.IN_CLEANING, 20, 0, 0, null);
                } else if (i <= 15) {
                    // 达清洗上限形态（清洗上限 50）：HOLD 待评估
                    applyState(c, CarrierStatus.HOLD, i == 14 ? 50 : 12, i == 14 ? 20 : 2,
                            i == 14 ? 2400 : 300, i == 14 ? "清洗上限（50 次）" : "人工停用（密封圈老化）");
                } else {
                    if (!bindDemoLot(c)) {
                        applyState(c, CarrierStatus.AVAILABLE, 0, 0, 0, null);
                        carrierRepository.save(c);
                        eventRecorder.append(c.getCarrierNo(), CarrierEventType.CREATE, null,
                                CarrierStatus.AVAILABLE, null, null);
                        n++;
                        continue;
                    }
                }
                carrierRepository.save(c);
                eventRecorder.append(c.getCarrierNo(), CarrierEventType.CREATE, null, c.getStatus(),
                        c.getCurrentLotNo(), null);
                n++;
            }
            return n;
        }

        private void applyState(MesCarrier c, CarrierStatus status, int cleanCount,
                int useCount, int usageMinutes, String holdReason) {
            c.setStatus(status);
            c.setCleanCount(cleanCount);
            c.setUseCount(useCount);
            c.setUsageMinutes(usageMinutes);
            c.setHoldReason(holdReason);
        }

        /** 绑定一台未绑定的演示批次（双侧互指）；无可用批次返回 false。 */
        private boolean bindDemoLot(MesCarrier c) {
            Lot lot = lotRepository.findAll().stream()
                    .filter(l -> !Boolean.TRUE.equals(l.getDeleted()))
                    .filter(l -> l.getStatus() != LotStatus.CANCELLED)
                    .filter(l -> l.getCarrierId() == null || l.getCarrierId().isBlank())
                    .findFirst().orElse(null);
            if (lot == null) {
                return false;
            }
            lot.setCarrierId(c.getCarrierNo());
            lotRepository.save(lot);
            c.setCurrentLotNo(lot.getLotNo());
            c.setBoundAt(java.time.LocalDateTime.now());
            c.setStatus(CarrierStatus.IN_USE);
            c.setUseCount(1);
            c.setFirstUseAt(java.time.LocalDateTime.now());
            return true;
        }
    }
}
