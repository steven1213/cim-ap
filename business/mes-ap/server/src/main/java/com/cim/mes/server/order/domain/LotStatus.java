package com.cim.mes.server.order.domain;

/**
 * 批次状态——Lot 是 WIP 的最小追溯单元，状态回答「这批货现在走到哪」。
 *
 * <p>取消是终态而非回退：已发工的 Lot 曾经真实进入生产流程，不能靠一次点击
 * 假装没发生过，只能置 {@link #CANCELLED} 并追加不可篡改履历。</p>
 */
public enum LotStatus {
    /** 已建批，尚未发放到产线。 */
    CREATED,
    /** 已发放，进入 WIP。 */
    RELEASED,
    /** 正在设备/工序上加工（P1 执行层流转写入）。 */
    RUNNING,
    /** 已冻结（OCAP / 异常锁定）。 */
    HOLD,
    /** 全工序完成；有报废时为异常完工，区分由质量结论承载。 */
    COMPLETED,
    /** 作废：永久终止，数量占用已回退，履历保留。 */
    CANCELLED
}
