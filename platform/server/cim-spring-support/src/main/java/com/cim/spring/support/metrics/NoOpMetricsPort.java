package com.cim.spring.support.metrics;

/**
 * 指标端口的空实现——宿主未装配 micrometer（无 cim-obs-starter/actuator）时的缺省，
 * 业务代码零感知；宿主接入观测后由 obs-starter 的 micrometer 实现覆盖
 * （{@code @ConditionalOnMissingBean}）。
 */
public class NoOpMetricsPort implements MetricsPort {

    @Override
    public void increment(String name, String... tags) {
        // no-op
    }

    @Override
    public void record(String name, long millis, String... tags) {
        // no-op
    }
}
