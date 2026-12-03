package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 建批命令——本地 API 与将来的 ERP/设备入口共用同一写入口，避免双轨实现。
 *
 * @param workOrderNo    已发工的工单号（批次只能从已发工工单拆出）
 * @param qty            批次数量（半导体以片数计）
 * @param uom            单位；留空时继承生产订单单位
 * @param lotType        批次类型；留空按 PRODUCTION
 * @param carrierId      载具（FOUP/Cassette）编号
 * @param slotCount      载具槽位数
 * @param scheduledStart 排程开工（须落在工单窗口内）
 * @param scheduledEnd   排程完工
 * @param remark         备注
 * @param traceId        链路 ID，写入履历
 */
public record LotCommand(
        String workOrderNo,
        BigDecimal qty,
        String uom,
        LotType lotType,
        String carrierId,
        Integer slotCount,
        LocalDateTime scheduledStart,
        LocalDateTime scheduledEnd,
        String remark,
        String traceId) {
}
