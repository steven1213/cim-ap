package com.cim.mds.server.equipment;

import java.util.Set;

import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 设备演示种子（设备执行域设计 §5.1）——三台演示设备（SBY×2、UDT×1），幂等 ensure。
 *
 * <p>为 MES 设备执行域演示提供数据源：EQP-DEMO-01/02 待机（可上机），
 * EQP-DEMO-03 非计划停机（TrackIn 硬门拒绝演示）。直接落 repository 绕过
 * 服务守门（种子口径，照 CarrierSpecDemoSeed）。</p>
 */
public final class EquipmentDemoSeed {

    private EquipmentDemoSeed() {}

    @Slf4j
    @Service
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        private final CimEquipmentRepository equipmentRepository;

        SeedService(CimEquipmentRepository equipmentRepository) {
            this.equipmentRepository = equipmentRepository;
        }

        @Override
        public String id() {
            return "equipment-demo";
        }

        @Override
        public Set<String> dependsOn() {
            return Set.of();
        }

        @Transactional
        public void seed() {
            int n = 0;
            n += ensure("EQP-DEMO-01", "清洗机台 A（演示）", "WET_PROCESS", "6", "SBY");
            n += ensure("EQP-DEMO-02", "光刻机台 A（演示）", "LITHO", "6", "SBY");
            n += ensure("EQP-DEMO-03", "检测机台 A（演示）", "INSPECT", "6", "UDT");
            if (n > 0) {
                log.info("[mds-equipment-seed] 演示种子完成：+{} 台设备", n);
            }
        }

        private int ensure(String code, String name, String classCode, String waferSize, String stateCode) {
            if (equipmentRepository.findByEquipmentCodeAndDeletedFalse(code).isPresent()) {
                return 0;
            }
            CimEquipment e = new CimEquipment();
            e.setEquipmentCode(code);
            e.setEquipmentName(name);
            e.setClassCode(classCode);
            e.setWaferSizes(waferSize);
            e.setControlMode("MANUAL");
            e.setProductionMode("PRODUCTION");
            e.setStateCode(stateCode);
            e.setEnabled(Boolean.TRUE);
            equipmentRepository.save(e);
            return 1;
        }
    }
}
