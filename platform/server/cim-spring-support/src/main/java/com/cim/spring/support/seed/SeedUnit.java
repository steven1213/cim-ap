package com.cim.spring.support.seed;

import java.util.Set;

/**
 * 种子单元契约——每个种子声明身份与前置依赖，由 {@link SeedOrchestrator}
 * 拓扑排序统一驱动，取代 ApplicationRunner 上 {@code @Order} 同级时序赌博
 * 与「显式先跑前置种子」workaround。
 *
 * <p>失败语义按子接口分档：{@link CatalogSeed}（系统正确性，失败即启动失败）
 * 与 {@link DemoSeed}（演示数据，失败仅告警不阻断）。</p>
 *
 * <p>宿主只需把种子实现为 {@code @Component}，编排器由
 * {@code SpringSupportAutoConfiguration} 在存在 SeedUnit Bean 时自动装配。</p>
 */
public interface SeedUnit {

    /** 唯一标识；其它单元的 {@link #dependsOn()} 引用此 id，撞 id 启动失败。 */
    String id();

    /** 前置种子 id 集合（仅声明直接依赖，链式传递由拓扑排序展开）；空集 = 无依赖。 */
    default Set<String> dependsOn() {
        return Set.of();
    }

    /** 幂等执行体（已存在即跳过，页面维护数据不被冲掉）；异常由编排器按种子语义处理。 */
    void seed();
}
