package com.cim.mes.server.execution;

import java.util.Set;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 设备投影演示种子（设备执行域设计 §5.1）——三台投影（SBY×2、UDT×1），幂等 ensure。
 *
 * <p>与 Flow 图投影兜底同口径：MQ 未装配/演示环境下设备执行页与 TrackIn
 * 下拉有数据可演。直接走投影服务 apply（版本 1 起，与消费路径同一份幂等逻辑）。</p>
 */
public final class EquipmentProjectionDemoSeed {

    private EquipmentProjectionDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        private final MesEquipmentProjectionService projectionService;

        @Override
        public String id() {
            return "mes-equipment-demo";
        }

        @Override
        public Set<String> dependsOn() {
            return Set.of();
        }

        @Override
        @Transactional
        public void seed() {
            int n = 0;
            n += ensure("EQP-DEMO-01", "清洗机台 A（演示）", "WET_PROCESS", "6", "SBY");
            n += ensure("EQP-DEMO-02", "光刻机台 A（演示）", "LITHO", "6", "SBY");
            n += ensure("EQP-DEMO-03", "检测机台 A（演示）", "INSPECT", "6", "UDT");
            if (n > 0) {
                log.info("[mes-equipment-demo] 演示种子完成：+{} 台设备投影", n);
            }
        }

        private int ensure(String code, String name, String classCode, String waferSize, String stateCode) {
            if (projectionService.apply(new MesEquipmentChangedPayload(
                    "seed-" + code, code, name, classCode, waferSize, null, null,
                    stateCode, 1L, "ACTIVE", null)) == MesEquipmentProjectionService.Outcome.APPLIED) {
                return 1;
            }
            return 0;
        }
    }
}
