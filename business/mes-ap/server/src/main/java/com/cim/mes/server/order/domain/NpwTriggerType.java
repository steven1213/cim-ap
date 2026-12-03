package com.cim.mes.server.order.domain;

/** NPW 建批触发来源；本轮只开放 MANUAL，其余为后续自动触发预留口径。 */
public enum NpwTriggerType {
    MANUAL,
    DAILY_MONITOR,
    WITH_WAFER,
    IDLE_SEASON,
    RECIPE_CHANGE,
    FILLER
}
