package com.cim.mes.server.execution;

import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

/**
 * 路线执行演示种子（V8）——Flow 图投影兜底，幂等 ensure。
 *
 * <p>生产环境由 MDS activate 事件经 {@code mds.flow.changed} 推送真实图（MQ 开启时）；
 * 本地 dev / MQ 未装配时由本种子经 {@code MesFlowGraphProjectionService.apply()} 兜底落图——
 * 复用同一 (FLOW, flow_code, flow_version) 幂等键，真实事件到达时同版本被跳过。</p>
 *
 * <p><b>图版本口径</b>：与 {@code MdFlowDemoSeed} 的 MD 投影兜底版本（1）对齐——
 * 工单建单时版本锚点优先取图投影版本，保证演示 Lot 的取图路径闭环。</p>
 *
 * <p><b>演示指引</b>：FLOW-DEMO-01 第 2 步带 holdPoint——TrackOut 后自动 HOLD，
 * 展示「步末暂停点」；批次首次过站自动定位首步（无需手工指位），过站前须先绑载具
 * （载具演示种子已含一台 IN_USE 绑定）。</p>
 */
public final class ExecutionDemoSeed {

    private ExecutionDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService implements com.cim.spring.support.seed.DemoSeed {

        /** 演示图节点定义。 */
        record StepDef(String stepId, int stepNo, String type, String code, String name,
                       String opCode, String recipeRef, String equipType, boolean holdPoint) {}

        /** FLOW-DEMO-01：START → PROCESS×3（中段 holdPoint）→ END，线性。 */
        static final List<StepDef> DEMO01 = List.of(
                new StepDef("s0", 1, "START", "ST-START", "投料", null, null, null, false),
                new StepDef("s1", 2, "PROCESS", "OP-CLEAN", "清洗", "OP-CLEAN-100", "RC-CLEAN-STD", "WET_BENCH", false),
                new StepDef("s2", 3, "PROCESS", "OP-LITHO", "光刻", "OP-LITHO-200", "RC-LITHO-6IN", "LITHO", true),
                new StepDef("s3", 4, "INSPECT", "OP-AOI", "外观检验", "OP-INS-300", null, "INSPECT", false),
                new StepDef("s4", 5, "END", "ST-END", "完成", null, null, null, false));

        /** FLOW-DEMO-02：START → PROCESS×2 → END。 */
        static final List<StepDef> DEMO02 = List.of(
                new StepDef("s0", 1, "START", "ST-START", "投料", null, null, null, false),
                new StepDef("s1", 2, "PROCESS", "OP-IMPL", "离子注入", "OP-IMPL-100", "RC-IMPL-6IN", "IMPLANT", false),
                new StepDef("s2", 3, "END", "ST-END", "完成", null, null, null, false));

        static final List<String> FLOW_CODES = List.of("FLOW-DEMO-01", "FLOW-DEMO-02");

        private final MesFlowGraphProjectionService projectionService;
        private final MesFlowStepRepository stepRepository;

        @Override
        public String id() {
            return "mes-execution-demo";
        }

        @Override
        public java.util.Set<String> dependsOn() {
            return java.util.Set.of("mes-lot-demo", "mes-carrier-demo");
        }

        @Override
        public void seed() {
            int n = ensureFlowGraphs();
            if (n > 0) {
                log.info("[mes-execution-demo] 演示种子完成：+{} 张 Flow 图投影", n);
            }
        }

        private int ensureFlowGraphs() {
            int n = 0;
            n += ensureGraph("FLOW-DEMO-01", "6英寸标准光刻路线（演示）", DEMO01);
            n += ensureGraph("FLOW-DEMO-02", "6英寸离子注入路线（演示）", DEMO02);
            return n;
        }

        private int ensureGraph(String flowCode, String flowName, List<StepDef> steps) {
            // 幂等：该路线任意版本已有图即跳过（真实 MDS 事件版本更高时同版本键被跳过）
            if (stepRepository.findTopByFlowCodeAndDeletedFalseOrderByFlowVersionDesc(flowCode).isPresent()) {
                return 0;
            }
            try {
                List<MesFlowGraphChangedPayload.StepPayload> stepPayloads = steps.stream()
                        .map(d -> new MesFlowGraphChangedPayload.StepPayload(
                                d.stepId(), d.stepNo(), d.type(), d.code(), d.name(),
                                d.opCode(), d.recipeRef(), d.equipType(), d.holdPoint(),
                                null, null))
                        .toList();
                // 边：MAIN 链式连接（P1 只投影不消费，图完整性供 P2）
                List<MesFlowGraphChangedPayload.EdgePayload> edgePayloads = new java.util.ArrayList<>();
                for (int i = 0; i < steps.size() - 1; i++) {
                    edgePayloads.add(new MesFlowGraphChangedPayload.EdgePayload(
                            steps.get(i).stepId(), steps.get(i + 1).stepId(), "MAIN", null));
                }
                projectionService.apply(new MesFlowGraphChangedPayload(
                        "mes-demo-flow-" + flowCode, flowCode, 1L,
                        MesFlowGraphProjectionService.STATE_ACTIVE,
                        flowName, "TECH-6IN", stepPayloads, edgePayloads, null));
                return 1;
            } catch (Exception e) {
                log.warn("[mes-execution-demo] Flow 图种子跳过 {}: {}", flowCode, e.getMessage());
                return 0;
            }
        }
    }
}
