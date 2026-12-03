package com.cim.mes.server.order.domain;

/**
 * 工单状态机（方案 §4.2）。P0 实现 CREATED → RELEASED → COMPLETED 主干与 HOLD/CANCEL。
 */
public enum WorkOrderStatus {
    CREATED,
    SCHEDULED,
    RELEASED,
    RUNNING,
    COMPLETED,
    HOLD,
    CANCELLED
}
