package com.cim.obs.metrics;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.cim.spring.support.metrics.MetricsPort;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * {@link MetricsPort} 的 micrometer 实现——把 spring-support 的指标端口
 * （GlobalExceptionHandler 错误计数、SeedOrchestrator 种子耗时）接入宿主
 * MeterRegistry，经 {@code management.*} 导出到 Prometheus/OTLP。
 *
 * <p>tags 约定：{@code "key=value"} 形式，按第一个 {@code =} 切分；
 * 畸形项（无 {@code =}）忽略，保证监控脏数据不进注册表。</p>
 */
public class MicrometerMetricsPort implements MetricsPort {

    private final MeterRegistry registry;

    public MicrometerMetricsPort(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void increment(String name, String... tags) {
        registry.counter(name, parseTags(tags)).increment();
    }

    @Override
    public void record(String name, long millis, String... tags) {
        Timer.builder(name)
                .tags(parseTags(tags))
                .register(registry)
                .record(millis, TimeUnit.MILLISECONDS);
    }

    /** "key=value" → micrometer tag 键值对（扁平数组）；畸形项忽略。 */
    private static String[] parseTags(String... tags) {
        List<String> pairs = new ArrayList<>();
        if (tags != null) {
            for (String tag : tags) {
                int eq = tag.indexOf('=');
                if (eq > 0 && eq < tag.length() - 1) {
                    pairs.add(tag.substring(0, eq));
                    pairs.add(tag.substring(eq + 1));
                }
            }
        }
        return pairs.toArray(new String[0]);
    }
}
