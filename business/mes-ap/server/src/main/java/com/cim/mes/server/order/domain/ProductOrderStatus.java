package com.cim.mes.server.order.domain;

/**
 * 生产订单状态机（方案 §4.1）。
 *
 * <p>RECEIVED 仅 ERP 下发落点；auto-confirm 打开时同事务转 CONFIRMED。
 * IN_PROGRESS 后不允许原地改数量/交期（变更走更大外部版本 + 工单调整）。</p>
 */
public enum ProductOrderStatus {
    DRAFT,
    RECEIVED,
    CONFIRMED,
    IN_PROGRESS,
    COMPLETED,
    CLOSED,
    HOLD,
    CANCELLED
}
