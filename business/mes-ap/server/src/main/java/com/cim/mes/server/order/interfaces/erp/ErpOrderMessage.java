package com.cim.mes.server.order.interfaces.erp;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * ERP 订单线缆 DTO——<b>只允许出现在防腐层</b>。
 *
 * <p>字段名沿用 ERP 口径（external* / *ExternalCode），中文/英文状态枚举、时间格式
 * 都由翻译器收敛为 MES 领域语义。违背这一点的字段不得进入 domain 包。</p>
 *
 * <p>产品描述/订单名称是自由文本（非编码），无需映射，翻译器收敛后直接透传；
 * 计划开工/完工时间沿用 ERP 时间格式，由翻译器解析为领域 UTC。</p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ErpOrderMessage(
        String externalSystem,
        String externalOrderNo,
        String externalLineNo,
        Long externalVersion,
        String orderName,
        String productExternalCode,
        String productVersion,
        String productDescription,
        String plantExternalCode,
        BigDecimal qty,
        String uom,
        String dueAt,
        String plannedStartAt,
        String plannedEndAt,
        String priorityExternal,
        String action,
        String occurredAt) {
}
