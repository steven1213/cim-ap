package com.cim.mes.server.execution;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * MDS Flow 结构化图事件载荷（消费端自持 DTO，与 MDS 发布侧 FlowGraphEventPublisher.FlowGraphPayload
 * 字段一一对应——两侧各持自己的类是集成事件的正确形态）。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MesFlowGraphChangedPayload(
        String eventId,
        String flowCode,
        Long flowVersion,
        String state,
        String flowName,
        String techCode,
        List<StepPayload> steps,
        List<EdgePayload> edges,
        String tenantId) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StepPayload(String stepId, Integer stepNo, String stepType,
                              String stepCode, String stepName, String operationCode,
                              String recipeRef, String equipType, Boolean holdPoint,
                              Integer qtimeMin, Integer qtimeMax) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EdgePayload(String fromStepId, String toStepId,
                              String edgeType, String conditionExpr) {
    }
}
