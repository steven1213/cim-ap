package com.cim.spring.support.seed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.cim.spring.support.metrics.MetricsPort;
import com.cim.spring.support.metrics.NoOpMetricsPort;

import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * 种子编排器——宿主唯一的种子 ApplicationRunner：收集全部 {@link SeedUnit}，
 * 按显式 {@code dependsOn} 拓扑排序后顺序驱动，根治「Runner 同级 @Order 时序不定」
 * 与「显式先跑前置种子 / 容忍缺失跳过 / 依赖排序靠运气」三种 workaround 并存。
 *
 * <p>失败语义分离：{@link CatalogSeed} 异常包装后直接抛出＝启动失败；
 * {@link DemoSeed} 异常仅告警，编排继续——演示数据可页面手工补建。</p>
 *
 * <p>编排本身 fail-fast：撞 id / 未知依赖 / 依赖环一律启动失败——沉默的错误排序
 * 比失败更难排查。{@code @Order(LOWEST_PRECEDENCE)} 保持外部契约：
 * 在 Flyway 迁移与平台种子全部完成后运行。</p>
 *
 * <p><b>多实例互斥</b>：宿主装配 {@link SeedLock}（DB 租约，见 {@link DataSourceSeedLock}）
 * 时先取锁再编排——同库多实例同时启动只有一方真正跑种子，另一方阻塞等待或超时失败，
 * 根治 check-then-insert 型种子的并发竞争（架构原则 5.1 N+1 / 5.8 水平扩展）。
 * 未装配锁（单实例或显式关闭）时行为与以往完全一致。</p>
 */
@Slf4j
@Order(Ordered.LOWEST_PRECEDENCE)
public class SeedOrchestrator implements ApplicationRunner {

    /** 互斥锁名（平台唯一；锁表按 lock_name 主键隔离不同用途）。 */
    static final String LOCK_NAME = "seed-orchestrator";

    private final List<SeedUnit> units;
    private final SeedLock lock;
    private final MetricsPort metrics;

    public SeedOrchestrator(List<SeedUnit> units) {
        this(units, null, null);
    }

    public SeedOrchestrator(List<SeedUnit> units, SeedLock lock, MetricsPort metrics) {
        this.units = List.copyOf(units);
        this.lock = lock;
        // 归一为 NoOp：失败路径（指标打点）不允许因端口缺席而 NPE
        this.metrics = metrics != null ? metrics : new NoOpMetricsPort();
    }

    @Override
    public void run(ApplicationArguments args) {
        if (lock != null) {
            lock.acquire();
        }
        try {
            orchestrate();
        } finally {
            if (lock != null) {
                lock.release();
            }
        }
    }

    private void orchestrate() {
        List<SeedUnit> ordered = topoSort(units);
        log.info("[cim-seed] 编排 {} 个种子单元：{}", ordered.size(),
                ordered.stream().map(SeedUnit::id).collect(Collectors.joining(" -> ")));
        for (SeedUnit unit : ordered) {
            long start = System.currentTimeMillis();
            try {
                unit.seed();
            } catch (Exception e) {
                metrics.increment("cim.seed.failure", "unit=" + unit.id(), "kind=" + kindOf(unit));
                if (unit instanceof DemoSeed) {
                    log.warn("[cim-seed] 演示种子 {} 失败（不阻断启动，可页面手工补建）：{}",
                            unit.id(), e.getMessage(), e);
                    continue;
                }
                throw new IllegalStateException("目录种子 " + unit.id() + " 失败，启动中止", e);
            }
            metrics.record("cim.seed.duration",
                    System.currentTimeMillis() - start, "unit=" + unit.id());
            log.info("[cim-seed] {} 完成（{} ms）", unit.id(), System.currentTimeMillis() - start);
        }
    }

    private static String kindOf(SeedUnit unit) {
        return unit instanceof DemoSeed ? "demo" : "catalog";
    }

    /** Kahn 拓扑排序：撞 id / 未知依赖 / 依赖环一律 IllegalStateException（fail-fast）。 */
    static List<SeedUnit> topoSort(List<SeedUnit> units) {
        Map<String, SeedUnit> byId = new LinkedHashMap<>();
        for (SeedUnit unit : units) {
            if (byId.put(unit.id(), unit) != null) {
                throw new IllegalStateException("种子 id 重复: " + unit.id());
            }
        }
        Map<String, Set<String>> deps = new HashMap<>();
        Map<String, List<String>> dependents = new HashMap<>();
        for (SeedUnit unit : units) {
            for (String dep : unit.dependsOn()) {
                if (!byId.containsKey(dep)) {
                    throw new IllegalStateException("种子 " + unit.id() + " 依赖未注册: " + dep);
                }
                dependents.computeIfAbsent(dep, k -> new ArrayList<>()).add(unit.id());
            }
            deps.put(unit.id(), unit.dependsOn());
        }
        // 入度 0 者进就绪队列（id 字典序，输出确定）；其余记剩余入度
        TreeSet<String> ready = new TreeSet<>();
        Map<String, Integer> pending = new HashMap<>();
        for (String id : byId.keySet()) {
            int n = deps.get(id).size();
            if (n == 0) {
                ready.add(id);
            } else {
                pending.put(id, n);
            }
        }
        List<SeedUnit> out = new ArrayList<>(units.size());
        while (!ready.isEmpty()) {
            String id = ready.pollFirst();
            out.add(byId.get(id));
            for (String dependentId : dependents.getOrDefault(id, List.of())) {
                int left = pending.merge(dependentId, -1, Integer::sum);
                if (left == 0) {
                    pending.remove(dependentId);
                    ready.add(dependentId);
                }
            }
        }
        if (out.size() < units.size()) {
            Set<String> cycle = new TreeSet<>(byId.keySet());
            out.forEach(u -> cycle.remove(u.id()));
            throw new IllegalStateException("种子依赖环: " + String.join(" -> ", cycle));
        }
        return out;
    }
}
