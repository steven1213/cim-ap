package com.cim.mes.server.execution;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cim.spring.support.web.Result;

import lombok.RequiredArgsConstructor;

/**
 * Flow 图投影查询（路线执行设计 §3.3）——执行工作台画进度用，只读本库投影。
 */
@RestController
@RequestMapping("/api/v1/mes/execution")
@RequiredArgsConstructor
public class MesFlowGraphQueryController {

    private final MesFlowStepRepository stepRepository;
    private final MesFlowEdgeRepository edgeRepository;

    /** 某版本整图（steps 按 step_no 升序 + edges）。 */
    @GetMapping("/flows")
    public Result<FlowGraphView> flowGraph(@RequestParam String flowCode,
                                           @RequestParam Long version) {
        List<MesFlowStep> steps =
                stepRepository.findByFlowCodeAndFlowVersionAndDeletedFalseOrderByStepNoAsc(flowCode, version);
        List<MesFlowEdge> edges =
                edgeRepository.findByFlowCodeAndFlowVersionAndDeletedFalse(flowCode, version);
        return Result.ok(FlowGraphView.of(steps, edges));
    }

    /** 图视图（节点 + 边）。 */
    public record FlowGraphView(String flowCode, Long flowVersion,
                                List<StepView> steps, List<EdgeView> edges) {

        static FlowGraphView of(List<MesFlowStep> steps, List<MesFlowEdge> edges) {
            List<StepView> sv = steps.stream().map(s -> new StepView(
                    s.getStepId(), s.getStepNo(), s.getStepType(), s.getStepCode(), s.getStepName(),
                    s.getOperationCode(), s.getRecipeRef(), s.getEquipType(), s.getHoldPoint(),
                    s.getQtimeMin(), s.getQtimeMax(), s.getFlowState())).toList();
            List<EdgeView> ev = edges.stream().map(e -> new EdgeView(
                    e.getFromStepId(), e.getToStepId(), e.getEdgeType(), e.getConditionExpr())).toList();
            String code = steps.isEmpty() ? null : steps.get(0).getFlowCode();
            Long ver = steps.isEmpty() ? null : steps.get(0).getFlowVersion();
            return new FlowGraphView(code, ver, sv, ev);
        }
    }

    public record StepView(String stepId, Integer stepNo, String stepType,
                           String stepCode, String stepName, String operationCode,
                           String recipeRef, String equipType, Boolean holdPoint,
                           Integer qtimeMin, Integer qtimeMax, String flowState) {
    }

    public record EdgeView(String fromStepId, String toStepId,
                           String edgeType, String conditionExpr) {
    }
}
