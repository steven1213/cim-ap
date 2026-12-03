package com.cim.mes.server.projection;

import java.util.List;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 产品投影演示种子——为 MES 建单页「从 MDS 选择启用产品」提供本地可选项。
 *
 * <p>生产环境由 MDS 的 {@code PRODUCT} 域事件经 outbox 推送真实产品（MQ 开启时），
 * 本种子仅在本地 dev / MQ 未装配时兜底：通过 {@link MdProjectionService#apply()} 落表，
 * 复用同样的 domain+entityId 唯一键与版本单调门，不绕过消费逻辑。</p>
 *
 * <p>{@link com.cim.spring.support.seed.DemoSeed}：失败仅告警不阻断启动；
 * 幂等靠 projection 唯一键——已有更高/相同版本的真实投影时不会被冲掉。</p>
 */
public final class MdProductDemoSeed {

    private MdProductDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        private static final String DOMAIN = "PRODUCT";
        private static final String STATE_ACTIVE = "ACTIVE";
        private static final String RELEASE_ID = "mes-demo-product-seed";

        private final MdProjectionService projectionService;

        @Override
        public String id() {
            return "mes-product-projection-demo";
        }

        @Override
        public Set<String> dependsOn() {
            return Set.of();
        }

        @Override
        public void seed() {
            // 版本给 1（低于真实 MDS event 的乐观锁版本时会被单调门跳过，保证真实数据优先）。
            List<ProductDef> defs = List.of(
                    new ProductDef("DEMO-PROD-01", "6英寸 P型硅晶圆（演示）", 1L),
                    new ProductDef("DEMO-PROD-02", "6英寸 N型外延片（演示）", 1L),
                    new ProductDef("DEMO-PROD-03", "6英寸 CIS 图像传感器（演示）", 1L));
            for (ProductDef d : defs) {
                try {
                    projectionService.apply(new MdReleasedPayload(
                            RELEASE_ID, DOMAIN, null, "demo-" + d.code(), d.code(),
                            d.version(), STATE_ACTIVE, d.name(), null,
                            java.time.Instant.now().toString()));
                } catch (Exception e) {
                    log.warn("[mes-product-demo] 产品投影种子跳过 {}: {}", d.code(), e.getMessage());
                }
            }
            log.info("[mes-product-demo] 产品投影演示种子完成（{} 条）", defs.size());
        }

        record ProductDef(String code, String name, long version) {}
    }
}
