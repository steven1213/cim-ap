package com.cim.spring.support.metrics;

/**
 * 指标端口的空实现——宿主未装配 micrometer（无 cim-obs-starter/actuator）时的缺省，
 * 业务代码零感知。消费端一律用 {@code ObjectProvider.getIfAvailable(NoOpMetricsPort::new)}
 * 取端口：本类刻意<b>不注册成 Bean</b>，否则会占住 bean 类型、使 obs-starter 的
 * {@code @ConditionalOnMissingBean(MetricsPort.class)} 永不生效（装配陷阱，见 MEMORY）。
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
