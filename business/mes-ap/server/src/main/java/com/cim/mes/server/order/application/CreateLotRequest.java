package com.cim.mes.server.order.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cim.mes.server.order.domain.LotType;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** 人工建批入参。 */
public record CreateLotRequest(
        @NotBlank String workOrderNo,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal qty,
        String uom,
        LotType lotType,
        String carrierId,
        @PositiveOrZero Integer slotCount,
        LocalDateTime scheduledStart,
        LocalDateTime scheduledEnd,
        String remark) {
}
