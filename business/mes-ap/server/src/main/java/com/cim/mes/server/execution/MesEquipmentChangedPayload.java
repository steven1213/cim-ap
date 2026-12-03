package com.cim.mes.server.execution;

/**
 * MDS 设备变更载荷（MES 侧镜像 record，设备执行域设计 §2.1/§2.3）——
 * 与 MDS 侧 EquipmentEventPublisher.EquipmentPayload 字段一致（跨域值对象，只传基本类型）。
 */
public record MesEquipmentChangedPayload(String eventId, String equipmentCode, String equipmentName,
                                         String classCode, String waferSizes,
                                         Integer batchMin, Integer batchMax,
                                         String stateCode, Long version,
                                         String state, String tenantId) {
}
