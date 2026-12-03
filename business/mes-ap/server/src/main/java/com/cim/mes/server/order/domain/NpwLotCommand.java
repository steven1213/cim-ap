package com.cim.mes.server.order.domain;

import java.math.BigDecimal;

/**
 * NPW 人工建批命令——与后续自动触发入口共用同一写入口，避免双轨实现。
 *
 * @param sourceLotNo  片源批次号（数量账来源，必填）
 * @param qty          本次占用片数
 * @param npwType      NPW 用途分类
 * @param triggerType  触发来源；本轮 API 固定 MANUAL
 * @param requester    申请人 / 责任组织
 * @param purpose      用途说明
 * @param equipmentId  目标机台
 * @param chamberId    目标腔体
 * @param recipeId     监控 / 工艺配方
 * @param recipeVersion 配方版本
 * @param carrierId    载具编号
 * @param slotCount    槽位数
 * @param remark       备注
 * @param traceId      链路 ID，写入履历
 */
public record NpwLotCommand(
        String sourceLotNo,
        BigDecimal qty,
        NpwType npwType,
        NpwTriggerType triggerType,
        String requester,
        String purpose,
        String equipmentId,
        String chamberId,
        String recipeId,
        String recipeVersion,
        String carrierId,
        Integer slotCount,
        String remark,
        String traceId) {
}
