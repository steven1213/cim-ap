package com.cim.spring.support.seed;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * 种子互斥配置（{@code cim.seed.lock.*}）。
 *
 * <p>多实例水平扩展时必须保持 {@link #enabled}（默认）开启；单实例部署无竞争，
 * 可显式关闭以省去锁表 DDL。</p>
 */
@Data
@ConfigurationProperties(prefix = "cim.seed.lock")
public class SeedLockProperties {

    /** 互斥开关（默认开启；宿主存在 DataSource 即装配 DB 租约）。 */
    private boolean enabled = true;

    /** 租约时长（毫秒）——须大于一次完整种子编排耗时；持有者崩溃后其他实例最迟等这么久接管。 */
    private long ttl = 300_000L;

    /** 等待租约的最大时长（毫秒）——超时启动中止（fail-fast，另一实例可能正在编排）。 */
    private long maxWait = 120_000L;
}
