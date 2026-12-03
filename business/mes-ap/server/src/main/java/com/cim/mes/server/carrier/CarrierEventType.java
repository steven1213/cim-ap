package com.cim.mes.server.carrier;

/**
 * 载具履历事件类型（只追加，不可涂改——对齐 mes-order-domain-rule）。
 */
public enum CarrierEventType {
    /** 批量创建。 */
    CREATE,
    /** 绑定批次。 */
    BIND,
    /** 解绑（置 DIRTY）。 */
    UNBIND,
    /** 开始清洗。 */
    CLEAN_START,
    /** 清洗完成（复位本周期计数；可能触发达上限 HOLD）。 */
    CLEAN_DONE,
    /** 停用（自动阈值 / 人工）。 */
    HOLD,
    /** 人工恢复（HOLD → AVAILABLE）。 */
    RELEASE,
    /** 报废（终态）。 */
    SCRAP,
    /** 阈值告警（绑定被拒 / 达清洗上限）。 */
    THRESHOLD_ALERT
}
