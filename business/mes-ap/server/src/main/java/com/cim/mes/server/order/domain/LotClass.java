package com.cim.mes.server.order.domain;

/**
 * 批次大类——单表分流的第一维度。
 *
 * <p>PRODUCT / ENGINEERING 挂工单、占订单数量；NPW 不挂工单，数量从片源批次扣。
 * 三者共用 lot_no、载具、履历与 WIP 基础设施，但数量账与生命周期互不混用。</p>
 */
public enum LotClass {
    PRODUCT,
    ENGINEERING,
    NPW
}
