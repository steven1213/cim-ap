package com.cim.mds.server.carrier;

import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 载具规格演示种子（V45）——两条演示规格（6 寸花篮 / 光罩盒），幂等 ensure。
 *
 * <p>与 {@code ConsBomDemoSeed} 同理用 Java 种子随 SeedOrchestrator 迁移后运行、
 * 按业务码查重「存在即跳过」。V45 旧台账（V31 三条演示载具）已废弃不迁移——
 * 实例层数据自 MES 批量创建产生，MDS 只留规格层。</p>
 */
public final class CarrierSpecDemoSeed {

    private CarrierSpecDemoSeed() {}

    @Slf4j
    @Service
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        @Override
        public String id() {
            return "carrier-spec-demo";
        }

        private final CimCarrierSpecRepository specRepository;

        SeedService(CimCarrierSpecRepository specRepository) {
            this.specRepository = specRepository;
        }

        @Transactional
        public void seed() {
            int n = 0;
            n += ensure("C25-6IN", "6 寸 25 片标准花篮", "CASSETTE", "6", 25,
                    50, 20, 2400);
            n += ensure("RC-6IN", "6 寸光罩盒", "RETICLE_BOX", "6", 2,
                    null, null, null);
            if (n > 0) {
                log.info("[mds-carrier-spec-seed] 演示种子完成：+{} 条规格", n);
            }
        }

        private int ensure(String specCode, String specName, String carrierType,
                String waferSize, Integer capacity, Integer cleanLimit,
                Integer useCountLimit, Integer usageTimeLimitMinutes) {
            if (specRepository.findBySpecCodeAndDeletedFalse(specCode).isPresent()) {
                return 0;
            }
            CimCarrierSpec s = new CimCarrierSpec();
            s.setSpecCode(specCode);
            s.setSpecName(specName);
            s.setCarrierType(carrierType);
            s.setWaferSize(waferSize);
            s.setCapacity(capacity);
            s.setCleanLimit(cleanLimit);
            s.setUseCountLimit(useCountLimit);
            s.setUsageTimeLimitMinutes(usageTimeLimitMinutes);
            s.setEnabled(Boolean.TRUE);
            specRepository.save(s);
            return 1;
        }
    }
}
