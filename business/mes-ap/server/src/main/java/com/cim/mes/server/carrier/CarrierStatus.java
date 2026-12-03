package com.cim.mes.server.carrier;

/**
 * 载具实例状态机（载具管理设计 v2 §4）。
 *
 * <pre>
 * AVAILABLE --bind--> IN_USE --unbind--> DIRTY --clean_start--> IN_CLEANING --clean_done--> AVAILABLE
 *   旁路：HOLD（达清洗上限自动 / 人工停用）--release(人工)--> AVAILABLE
 *         任意非终态 --scrap--> SCRAPPED（终态）
 * </pre>
 */
public enum CarrierStatus {
    /** 空闲可用（可绑定批次）。 */
    AVAILABLE,
    /** 使用中（已绑定批次）。 */
    IN_USE,
    /** 用过必脏（解绑即置；需清洗后才能再投用）。 */
    DIRTY,
    /** 清洗中。 */
    IN_CLEANING,
    /** 停用（达清洗上限自动置入评估 / 人工停用；release 人工恢复）。 */
    HOLD,
    /** 报废（终态，履历保留）。 */
    SCRAPPED
}
