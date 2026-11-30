package com.cim.spring.support.seed;

/**
 * 演示种子——演示数据装配（缺失可在页面手工补建）：执行失败仅告警不阻断启动；
 * 依赖的演示链前置就绪由 {@link SeedUnit#dependsOn()} 拓扑排序保证。
 */
public interface DemoSeed extends SeedUnit {
}
