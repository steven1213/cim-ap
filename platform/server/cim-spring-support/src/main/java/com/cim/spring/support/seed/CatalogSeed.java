package com.cim.spring.support.seed;

/**
 * 目录种子——系统正确性依赖（控制台权限/菜单/授权、业务字典、域字典等），
 * 缺失即对应写入链路带病：执行失败包装后直接抛出，让启动失败（fail-fast）。
 */
public interface CatalogSeed extends SeedUnit {
}
