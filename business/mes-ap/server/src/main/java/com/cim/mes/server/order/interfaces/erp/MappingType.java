package com.cim.mes.server.order.interfaces.erp;

/** 需要维护的 ERP ↔ MES/MDS 编码映射类型（方案 §7）。 */
public enum MappingType {
    MATERIAL,
    PLANT,
    WORK_CENTER,
    UOM,
    PRIORITY,
    REASON_CODE,
    FLOW
}
