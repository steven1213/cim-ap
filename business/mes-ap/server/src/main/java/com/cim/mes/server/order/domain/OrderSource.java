package com.cim.mes.server.order.domain;

/**
 * 生产订单来源。LOCAL / ERP 共用同一张表与同一条领域写入路径，
 * 来源只是字段，不是两套实现（方案 §2）。
 */
public enum OrderSource {
    LOCAL,
    ERP
}
