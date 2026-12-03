package com.cim.mes.server.order.domain;

/** 批次类型：MONITOR / DUMMY 不参与产品良率与产能核算。 */
public enum LotType {
    PRODUCTION,
    ENGINEERING,
    MONITOR,
    DUMMY
}
