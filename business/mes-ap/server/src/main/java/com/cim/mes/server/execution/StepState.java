package com.cim.mes.server.execution;

/** Lot 步内子状态（mes_lot.step_state）。 */
public enum StepState {
    /** 待进站（未上机）。 */
    IDLE,
    /** 已上机加工中（TrackIn 后、TrackOut 前）。 */
    TRACKED_IN
}
