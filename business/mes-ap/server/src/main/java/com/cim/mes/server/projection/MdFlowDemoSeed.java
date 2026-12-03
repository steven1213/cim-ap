package com.cim.mes.server.projection;

import java.util.List;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Flow 投影演示种子——为 MES 工单页提供可引用的 ACTIVE 工艺路线。
 *
 * <p>生产环境由 MDS 的 {@code FLOW} 域事件经 outbox 推送真实路线；本种子仅在本地 dev /
 * MQ 未装配时兜底，复用 {@link MdProjectionService#apply()} 的 domain+entityId 唯一键与
 * 版本单调门，不绕过消费逻辑。{@link com.cim.spring.support.seed.DemoSeed} 失败仅告警。</p>
 */
public final class MdFlowDemoSeed {

    private MdFlowDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        private static final String DOMAIN = "FLOW";
        private static final String STATE_ACTIVE = "ACTIVE";
        private static final String RELEASE_ID = "mes-demo-flow-seed";

        private final MdProjectionService projectionService;

        @Override
        public String id() {
            return "mes-flow-projection-demo";
        }

        @Override
        public Set<String> dependsOn() {
            return Set.of();
        }

        @Override
        public void seed() {
            List<FlowDef> defs = List.of(
                    new FlowDef("FLOW-DEMO-01", "6英寸标准光刻路线（演示）", 1L),
                    new FlowDef("FLOW-DEMO-02", "6英寸离子注入路线（演示）", 1L));
            for (FlowDef d : defs) {
                try {
                    projectionService.apply(new MdReleasedPayload(
                            RELEASE_ID, DOMAIN, null, "demo-" + d.code(), d.code(),
                            d.version(), STATE_ACTIVE, d.name(), null,
                            java.time.Instant.now().toString()));
                } catch (Exception e) {
                    log.warn("[mes-flow-demo] Flow 投影种子跳过 {}: {}", d.code(), e.getMessage());
                }
            }
            log.info("[mes-flow-demo] Flow 投影演示种子完成（{} 条）", defs.size());
        }

        record FlowDef(String code, String name, long version) {}
    }
}
