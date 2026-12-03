package com.cim.mes.server.execution;

import java.time.LocalDateTime;

import com.cim.core.port.IdGenerator;
import com.cim.mq.core.IntegrationEvent;
import com.cim.mq.listener.MqListener;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * MDS Flow 结构化图事件的消费端：解析载荷 → 幂等落图投影（路线执行设计 §3.3）。
 *
 * <p><b>幂等口径</b>：框架层 eventId 去重；业务层按 {@code (FLOW, flow_code, flow_version)}
 * 唯一键「版本不可变」语义去重——MDS 保证生效版本不可原地改（改动一律 copy 新版本），
 * 因此同一 (flowCode, flowVersion) 的 ACTIVE 图只落一次，重复投递直接跳过
 * （无需 mds_version 单调门：不同版本 flowCode 不同，同版本无新事件形态）。</p>
 *
 * <p><b>DISABLED 语义</b>：仅把该版本的 {@code flow_state} 标记为 DISABLED，
 * <b>不删除投影行</b>——在制 Lot 仍按旧版本图执行（旧批旧路线）。</p>
 *
 * <p>ACTIVE 落库为<b>整图替换式</b>（先删后插，必须 flush——同事务先删后插的 UK 冲突坑）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MesFlowGraphProjectionService {

    /** MDS Flow 图发布主题（与 MDS 发布侧 FlowGraphEventPublisher.TOPIC 对齐；本 AP 自持常量）。 */
    public static final String TOPIC_FLOW_GRAPH = "mds.flow.changed";
    /** 消费组：与通用主数据投影同组（同一 MES 实例消费）。 */
    public static final String GROUP_MES_PROJECTION = "mes-projection";
    /** 业务幂等键域编码。 */
    public static final String DOMAIN_FLOW = "FLOW";
    public static final String STATE_ACTIVE = "ACTIVE";
    public static final String STATE_DISABLED = "DISABLED";

    private final MesFlowStepRepository stepRepository;
    private final MesFlowEdgeRepository edgeRepository;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    /** 应用结果（供测试断言，不暴露为 API）。 */
    public enum Outcome { APPLIED, MARKED_DISABLED, SKIPPED_DUPLICATE, SKIPPED_UNKNOWN_VERSION }

    /**
     * MQ 入口：框架在调用前已做 eventId 幂等 + 重试 + 死信包裹。
     */
    @MqListener(topic = TOPIC_FLOW_GRAPH, group = GROUP_MES_PROJECTION)
    public void onFlowGraphChanged(IntegrationEvent event) {
        try {
            MesFlowGraphChangedPayload payload =
                    objectMapper.readValue(event.payload(), MesFlowGraphChangedPayload.class);
            apply(payload);
        } catch (Exception e) {
            // 抛 RuntimeException 交框架重试/死信，不吞
            throw new IllegalStateException("解析 MDS Flow 图事件失败: eventId=" + event.id(), e);
        }
    }

    /** 幂等应用一张图投影。 */
    @Transactional
    public Outcome apply(MesFlowGraphChangedPayload p) {
        if (STATE_DISABLED.equals(p.state())) {
            if (!stepRepository.existsByFlowCodeAndFlowVersionAndDeletedFalse(p.flowCode(), p.flowVersion())) {
                log.info("[mes-flow-graph] DISABLED 但本地无此版本投影，跳过: flow={} v{}",
                        p.flowCode(), p.flowVersion());
                return Outcome.SKIPPED_UNKNOWN_VERSION;
            }
            stepRepository.findByFlowCodeAndFlowVersionAndDeletedFalseOrderByStepNoAsc(
                            p.flowCode(), p.flowVersion())
                    .forEach(s -> {
                        s.setFlowState(STATE_DISABLED);
                        s.setSyncedAt(LocalDateTime.now());
                        stepRepository.save(s);
                    });
            log.info("[mes-flow-graph] 标记失效: flow={} v{}", p.flowCode(), p.flowVersion());
            return Outcome.MARKED_DISABLED;
        }

        if (stepRepository.existsByFlowCodeAndFlowVersionAndDeletedFalse(p.flowCode(), p.flowVersion())) {
            // 版本不可变：同一 (flowCode, flowVersion) 只落一次
            log.debug("[mes-flow-graph] 跳过重复版本: flow={} v{}", p.flowCode(), p.flowVersion());
            return Outcome.SKIPPED_DUPLICATE;
        }

        // 整图替换式落库：防御性清残留（含软删行），先删后插必须 flush
        edgeRepository.deleteByFlowCodeAndFlowVersion(p.flowCode(), p.flowVersion());
        stepRepository.deleteByFlowCodeAndFlowVersion(p.flowCode(), p.flowVersion());
        stepRepository.flush();

        LocalDateTime now = LocalDateTime.now();
        for (MesFlowGraphChangedPayload.StepPayload s : p.steps()) {
            MesFlowStep row = new MesFlowStep();
            row.setId(idGenerator.nextId());
            row.setFlowCode(p.flowCode());
            row.setFlowVersion(p.flowVersion());
            row.setStepId(s.stepId());
            row.setStepNo(s.stepNo());
            row.setStepType(s.stepType());
            row.setStepCode(s.stepCode());
            row.setStepName(s.stepName());
            row.setOperationCode(s.operationCode());
            row.setRecipeRef(s.recipeRef());
            row.setEquipType(s.equipType());
            row.setHoldPoint(Boolean.TRUE.equals(s.holdPoint()));
            row.setQtimeMin(s.qtimeMin());
            row.setQtimeMax(s.qtimeMax());
            row.setFlowState(STATE_ACTIVE);
            row.setSyncedAt(now);
            stepRepository.save(row);
        }
        for (MesFlowGraphChangedPayload.EdgePayload e : p.edges()) {
            MesFlowEdge row = new MesFlowEdge();
            row.setId(idGenerator.nextId());
            row.setFlowCode(p.flowCode());
            row.setFlowVersion(p.flowVersion());
            row.setFromStepId(e.fromStepId());
            row.setToStepId(e.toStepId());
            row.setEdgeType(e.edgeType());
            row.setConditionExpr(e.conditionExpr());
            row.setSyncedAt(now);
            edgeRepository.save(row);
        }
        log.info("[mes-flow-graph] 落图: flow={} v{} state={} steps={} edges={}",
                p.flowCode(), p.flowVersion(), p.state(), p.steps().size(), p.edges().size());
        return Outcome.APPLIED;
    }
}
