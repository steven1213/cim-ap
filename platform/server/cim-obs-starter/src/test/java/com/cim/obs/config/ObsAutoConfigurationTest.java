package com.cim.obs.config;

import com.cim.obs.metrics.MetricsRegistry;
import com.cim.spring.support.config.SpringSupportAutoConfiguration;
import com.cim.spring.support.metrics.MetricsPort;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ObsAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ObsAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class)
            .withPropertyValues("cim.obs.enabled=true");

    @Test
    @DisplayName("启用时提供 MetricsRegistry 且指标带 cim. 前缀并落入注册表")
    void providesMetricsRegistry() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(MetricsRegistry.class);
            MeterRegistry registry = context.getBean(MeterRegistry.class);
            MetricsRegistry metrics = context.getBean(MetricsRegistry.class);

            metrics.counter("login.total").increment();

            assertThat(registry.find("cim.login.total").counter()).isNotNull();
        });
    }

    @Test
    @DisplayName("关闭时整体降级，不暴露 MetricsRegistry")
    void disabledWhenPropertyOff() {
        runner.withPropertyValues("cim.obs.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(MetricsRegistry.class);
        });
    }

    @Test
    @DisplayName("指标前缀可由 cim.obs.metrics.prefix 覆盖（公共标签统一走 management.metrics.tags）")
    void appliesCustomPrefix() {
        runner.withPropertyValues("cim.obs.metrics.prefix=app.")
                .run(context -> {
                    MeterRegistry registry = context.getBean(MeterRegistry.class);
                    context.getBean(MetricsRegistry.class).counter("order.created").increment();
                    assertThat(registry.find("app.order.created").counter()).isNotNull();
                });
    }

    @Test
    @DisplayName("与 spring-support 同加载时：MetricsPort 必须是 micrometer 实现而非 NoOp（装配顺序回归）")
    void overridesSpringSupportNoOpMetricsPort() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        SpringSupportAutoConfiguration.class, ObsAutoConfiguration.class))
                .withUserConfiguration(TestConfig.class)
                .withPropertyValues("cim.obs.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(MetricsPort.class);
                    assertThat(context.getBean(MetricsPort.class))
                            .as("obs 的 micrometer 实现必须覆盖 spring-support 的 NoOp")
                            .isInstanceOf(com.cim.obs.metrics.MicrometerMetricsPort.class);
                    context.getBean(MetricsPort.class).increment("cim.errors", "code=5000", "http=500");
                    assertThat(context.getBean(MeterRegistry.class).find("cim.errors").counter()).isNotNull();
                });
    }

    @Test
    @DisplayName("本 starter 不再注册 MeterFilter（公共标签由 Boot 的 management.metrics.tags 统一套用）")
    void doesNotRegisterMeterFilter() {
        runner.withPropertyValues("management.metrics.tags.app=cim-ap")
                .run(context -> assertThat(context).doesNotHaveBean(MeterFilter.class));
    }

    @Configuration
    static class TestConfig {
        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
