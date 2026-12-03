package com.cim.mes.server.order.domain;

/**
 * NPW 生命周期阶段（行业 Prepare → InUse → Recycle 口径）。
 *
 * <p>本轮只启用 PREPARE / WAIT_INUSE / IN_USE / AFTER_INUSE 与 SCRAPPED 的留痕；
 * 复用次数阈值、再生与降级属后续范围，字段先留列不驱动状态。</p>
 */
public enum NpwStage {
    PREPARE,
    WAIT_INUSE,
    IN_USE,
    AFTER_INUSE,
    AFTER_RECYCLE,
    SCRAPPED
}
