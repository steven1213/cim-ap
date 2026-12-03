package com.cim.mes.server.order.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 本地创建生产订单入参（ERP 来源不走本 API，走防腐层事件）。 */
public record CreateProductOrderRequest(
        String orderName,
        @NotBlank String productCode,
        String productVersion,
        String productDescription,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal qtyOrdered,
        @NotBlank String uom,
        Integer priority,
        LocalDateTime dueAt,
        LocalDateTime plannedStartAt,
        LocalDateTime plannedEndAt) {
}
