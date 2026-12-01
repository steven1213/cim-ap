package com.cim.spring.support.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cim.spring.support.metrics.MetricsPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * SeedOrchestrator 编排语义测试（纯单元，零 Spring）——拓扑排序正确性、
 * fail-fast 三态（撞 id / 未知依赖 / 依赖环）、目录与演示失败语义分离。
 */
class SeedOrchestratorTest {

    /** 可编程桩单元：记录执行序，可选抛异常。 */
    private abstract static class StubUnit implements SeedUnit {
        final String id;
        final Set<String> deps;
        final RuntimeException failure;
        final List<String> journal;

        StubUnit(String id, Set<String> deps, RuntimeException failure, List<String> journal) {
            this.id = id;
            this.deps = deps;
            this.failure = failure;
            this.journal = journal;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Set<String> dependsOn() {
            return deps;
        }

        @Override
        public void seed() {
            if (failure != null) {
                throw failure;
            }
            journal.add(id);
        }
    }

    private static final class StubCatalog extends StubUnit {
        StubCatalog(String id, Set<String> deps, RuntimeException failure, List<String> journal) {
            super(id, deps, failure, journal);
        }
    }

    private static final class StubDemo extends StubUnit implements DemoSeed {
        StubDemo(String id, Set<String> deps, RuntimeException failure, List<String> journal) {
            super(id, deps, failure, journal);
        }
    }

    private static SeedUnit catalog(String id, Set<String> deps, List<String> journal) {
        return new StubCatalog(id, deps, null, journal);
    }

    private static SeedUnit demo(String id, Set<String> deps, List<String> journal) {
        return new StubDemo(id, deps, null, journal);
    }

    // ------------------------------------------------------------------ topoSort

    @Test
    void depsRunBeforeDependents() {
        List<SeedUnit> units = List.of(
                demo("consbom-demo", Set.of("process-demo", "edc-demo"), new ArrayList<>()),
                demo("edc-demo", Set.of(), new ArrayList<>()),
                demo("process-demo", Set.of("dict"), new ArrayList<>()),
                catalog("dict", Set.of(), new ArrayList<>()));
        List<String> ids = SeedOrchestrator.topoSort(units).stream().map(SeedUnit::id).toList();
        assertThat(ids).containsExactly("dict", "edc-demo", "process-demo", "consbom-demo");
    }

    @Test
    void unknownDependencyFailsFast() {
        List<SeedUnit> units = List.of(demo("a", Set.of("ghost"), new ArrayList<>()));
        assertThatThrownBy(() -> SeedOrchestrator.topoSort(units))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ghost").hasMessageContaining("依赖未注册");
    }

    @Test
    void cycleFailsFast() {
        List<SeedUnit> units = List.of(
                demo("a", Set.of("b"), new ArrayList<>()),
                demo("b", Set.of("a"), new ArrayList<>()));
        assertThatThrownBy(() -> SeedOrchestrator.topoSort(units))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("依赖环");
    }

    @Test
    void duplicateIdFailsFast() {
        List<SeedUnit> units = List.of(
                demo("a", Set.of(), new ArrayList<>()),
                demo("a", Set.of(), new ArrayList<>()));
        assertThatThrownBy(() -> SeedOrchestrator.topoSort(units))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("种子 id 重复");
    }

    @Test
    void outputIsDeterministicAmongIndependentUnits() {
        List<SeedUnit> units = List.of(
                demo("shift", Set.of(), new ArrayList<>()),
                demo("console", Set.of(), new ArrayList<>()),
                demo("dict", Set.of(), new ArrayList<>()));
        List<String> ids = SeedOrchestrator.topoSort(units).stream().map(SeedUnit::id).toList();
        assertThat(ids).containsExactly("console", "dict", "shift");
    }

    // ------------------------------------------------------------------ 失败语义

    @Test
    void demoFailureWarnsAndOrchestrationContinues() {
        List<String> journal = new ArrayList<>();
        List<SeedUnit> units = List.of(
                new StubDemo("broken-demo", Set.of(), new RuntimeException("演示链断"), journal),
                catalog("after", Set.of(), journal));
        new SeedOrchestrator(units).run(null);
        // 演示种子失败仅告警：后续目录种子仍执行
        assertThat(journal).containsExactly("after");
    }

    @Test
    void catalogFailureAbortsStartup() {
        List<String> journal = new ArrayList<>();
        List<SeedUnit> units = List.of(
                new StubCatalog("broken-catalog", Set.of(), new IllegalStateException("库不可用"), journal),
                demo("never", Set.of(), journal));
        assertThatThrownBy(() -> new SeedOrchestrator(units).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("目录种子 broken-catalog 失败");
        // 目录种子失败即中止：后续演示种子不执行
        assertThat(journal).isEmpty();
    }

    @Test
    void allSucceedsInDeclaredOrder() {
        List<String> journal = new ArrayList<>();
        List<SeedUnit> units = List.of(
                demo("consbom-demo", Set.of("process-demo"), journal),
                demo("process-demo", Set.of("dict"), journal),
                catalog("dict", Set.of(), journal));
        new SeedOrchestrator(units).run(null);
        assertThat(journal).containsExactly("dict", "process-demo", "consbom-demo");
    }

    // ------------------------------------------------------------------ 指标接线

    /** 捕获型指标桩。 */
    private record CapturingMetrics(List<String> counts, List<String> durations)
            implements MetricsPort {
        @Override
        public void increment(String name, String... tags) {
            counts.add(name + tags.length);
        }

        @Override
        public void record(String name, long millis, String... tags) {
            durations.add(name);
        }
    }

    @Test
    void successRecordsDurationAndFailureCountsByKind() {
        List<String> journal = new ArrayList<>();
        List<SeedUnit> units = List.of(
                new StubDemo("broken-demo", Set.of(), new RuntimeException("演示链断"), journal),
                catalog("after", Set.of(), journal));
        CapturingMetrics metrics = new CapturingMetrics(new ArrayList<>(), new ArrayList<>());
        new SeedOrchestrator(units, null, metrics).run(null);
        // 成功单元记耗时；失败演示种子按 kind=demo 计数
        assertThat(metrics.durations()).containsExactly("cim.seed.duration");
        assertThat(metrics.counts()).containsExactly("cim.seed.failure2");
    }
}
