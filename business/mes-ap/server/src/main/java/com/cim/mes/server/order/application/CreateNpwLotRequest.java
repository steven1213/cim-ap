package com.cim.mes.server.order.application;

import java.math.BigDecimal;

import com.cim.mes.server.order.domain.NpwTriggerType;
import com.cim.mes.server.order.domain.NpwType;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** NPW 人工建批入参。 */
public record CreateNpwLotRequest(
        @NotBlank String sourceLotNo,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal qty,
        NpwType npwType,
        NpwTriggerType triggerType,
        String requester,
        String purpose,
        String equipmentId,
        String chamberId,
        String recipeId,
        String recipeVersion,
        String carrierId,
        @PositiveOrZero Integer slotCount,
        String remark) {
}
