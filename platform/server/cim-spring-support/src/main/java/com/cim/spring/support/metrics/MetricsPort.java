package com.cim.spring.support.metrics;

/**
 * 平台指标端口——「监控设计」的最小接线面（架构原则 5.4：设计期就要考虑监控）。
 *
 * <p>spring-support 不依赖 micrometer（依赖闭包由宿主决定）：宿主装配了
 * {@code cim-obs-starter}（或自带 MeterRegistry）时由其覆盖实现，指标进入
 * micrometer/Prometheus；未装配时用 {@link NoOpMetricsPort}，业务代码零感知。
 * 全平台统一口径：</p>
 * <ul>
 *   <li>错误计数：{@code cim.errors}（tags: code=业务码, http=HTTP 状态）——
 *       在 GlobalExceptionHandler 一处接线即覆盖全部 AP；</li>
 *   <li>种子耗时：{@code cim.seed.duration}（tags: unit=种子 id）——
 *       启动期健康度观测点。</li>
 * </ul>
 */
public interface MetricsPort {

    /** 计数器 +1。{@code tags} 为 {@code "key=value"} 形式，实现方负责解析；畸形项忽略。 */
    void increment(String name, String... tags);

    /** 记录一次耗时（毫秒）。{@code tags} 为 {@code "key=value"} 形式。 */
    void record(String name, long millis, String... tags);
}
