package com.cim.mes.server.order.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 人工建工单入参（P0；自动拆分在 P2）。 */
public record CreateWorkOrderRequest(
        @NotBlank String orderNo,
        @NotBlank String flowCode,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal qtyPlanned,
        String siteCode,
        String areaCode,
        String bayCode,
        String stageCode,
        LocalDateTime scheduledStart,
        LocalDateTime scheduledEnd) {
}
