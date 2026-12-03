package com.cim.mes.server.order;

import java.math.BigDecimal;
import java.util.Set;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.order.domain.LotClass;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.NpwLotCommand;
import com.cim.mes.server.order.domain.NpwLotService;
import com.cim.mes.server.order.domain.NpwSourceBank;
import com.cim.mes.server.order.domain.NpwSourceLot;
import com.cim.mes.server.order.domain.NpwSourceLotRepository;
import com.cim.mes.server.order.domain.NpwSourceStatus;
import com.cim.mes.server.order.domain.NpwTriggerType;
import com.cim.mes.server.order.domain.NpwType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * NPW 演示种子：两条片源批次 + 一张已建 NPW 批次。
 *
 * <p>走 {@link NpwLotService#create} 守门，不绕过数量账；按固定片源号与批次号判重，
 * 重复启动幂等。{@link com.cim.spring.support.seed.DemoSeed} 失败仅告警。</p>
 */
public final class MesNpwDemoSeed {

    private MesNpwDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        private final NpwSourceLotRepository sourceRepository;
        private final LotRepository lotRepository;
        private final NpwLotService npwLotService;
        private final IdGenerator idGenerator;

        @Override
        public String id() {
            return "mes-npw-demo";
        }

        @Override
        public Set<String> dependsOn() {
            return Set.of("mes-console");
        }

        @Override
        public void seed() {
            try {
                NpwSourceLot monitor = source("NPW-SRC-MON-01", NpwType.MONITOR, "NEW1",
                        new BigDecimal("25"), "FOUP-NPW-MON-01");
                NpwSourceLot season = source("NPW-SRC-SEA-01", NpwType.SEASON, "OLD1",
                        new BigDecimal("25"), "FOUP-NPW-SEA-01");
                log.info("[mes-npw-demo] 片源就绪: {} / {}", monitor.getSourceLotNo(), season.getSourceLotNo());

                boolean exists = lotRepository.findByDeletedFalseOrderByCreateTimeDesc().stream()
                        .anyMatch(l -> l.getLotClass() == LotClass.NPW && "demo-seed".equals(l.getRemark()));
                if (!exists) {
                    npwLotService.create(new NpwLotCommand(
                            monitor.getSourceLotNo(), new BigDecimal("5"), NpwType.MONITOR,
                            NpwTriggerType.MANUAL, "PIE-DEMO", "机台日监控",
                            "ETCH-01", "CH-A", "MON-ETCH-DAILY", "V1", null, 25,
                            "demo-seed", "demo-seed"));
                }
            } catch (Exception e) {
                log.warn("[mes-npw-demo] 演示数据跳过: {}", e.getMessage());
            }
        }

        /** 幂等：片源号已存在则直接返回。 */
        private NpwSourceLot source(String no, NpwType type, String grade, BigDecimal qty, String carrier) {
            NpwSourceLot existing = sourceRepository.findBySourceLotNoAndDeletedFalse(no).orElse(null);
            if (existing != null) {
                return existing;
            }
            NpwSourceLot s = new NpwSourceLot();
            String id = idGenerator.nextId();
            s.setId(id);
            s.setSourceLotNo(no);
            s.setNpwType(type);
            s.setWaferGrade(grade);
            s.setQtyTotal(qty);
            s.setQtyAvailable(qty);
            s.setUom("EA");
            s.setBank(NpwSourceBank.WAIT_INUSE);
            s.setCarrierId(carrier);
            s.setSlotCount(25);
            s.setStatus(NpwSourceStatus.AVAILABLE);
            s.setRemark("演示片源批次");
            return sourceRepository.save(s);
        }
    }
}
