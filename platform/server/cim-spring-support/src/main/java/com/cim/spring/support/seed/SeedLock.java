package com.cim.spring.support.seed;

/**
 * 种子启动互斥端口——多实例水平扩展守卫（架构原则 5.1 N+1 / 5.8 水平扩展）。
 *
 * <p>同一宿主多实例同时启动时，check-then-insert 型种子的并发竞争可能使
 * CatalogSeed 落败方启动中止；编排器取得互斥租约后再驱动种子即可根治。
 * 实现方须保证两条语义：</p>
 * <ul>
 *   <li><b>互斥</b>：同一时刻至多一个进程持有租约；</li>
 *   <li><b>崩溃自愈</b>：持有者宕机后租约在有限时间内可被其他实例接管。</li>
 * </ul>
 *
 * <p>实现见 {@link DataSourceSeedLock}（基于宿主 DataSource 的 DB 租约，
 * 零额外中间件依赖）；部署了 Redis 且要求更低延迟时可自行替换
 * （{@code @ConditionalOnMissingBean} 允许覆盖）。</p>
 */
public interface SeedLock {

    /**
     * 阻塞直至取得租约。
     *
     * @throws IllegalStateException 超过最大等待时间仍未取得——种子编排中止＝启动失败
     *                               （fail-fast：宁可让后来者启动失败，也不静默并发跑种子）
     */
    void acquire();

    /** 释放本进程持有的租约。实现不应抛出异常（释放失败由租约到期兜底）。 */
    void release();
}
