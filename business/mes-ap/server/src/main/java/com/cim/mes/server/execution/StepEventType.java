package com.cim.mes.server.execution;

/** Move 事务链事件类型（mes_lot_step_hist.event_type）。 */
public enum StepEventType {
    MOVE_IN,
    TRACK_IN,
    TRACK_OUT,
    MOVE_OUT,
    /** 批次完工（最后一步报工完成后收口）。 */
    COMPLETE,
    HOLD,
    RELEASE,
    /** TrackOut 命中步末 holdPoint 自动暂停（与人工 HOLD 区分）。 */
    AUTO_HOLD
}
