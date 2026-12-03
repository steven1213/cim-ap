package com.cim.mds.server.flow;

import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mq.OutboxIntegrationEventPublisher;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Flow 结构化图发布器——路线 activate/disable 后经 outbox 下发 MES 执行投影（路线执行设计 §3.1）。
 *
 * <p><b>独立主题 {@code mds.flow.changed}</b>：结构化图载荷（steps/edges 数组）专属，
 * 不复用 {@code mds.md.released} 通用主数据契约（通用契约走大载荷外置引用，只有状态没有图）。
 * MES 幂等键 (FLOW, flow_code, flow_version)。</p>
 *
 * <p><b>发布范围</b>：仅 activate（ACTIVE 全图）与 disable（DISABLED 空 steps）——
 * UNFROZEN/FROZEN 对下游不可见，copy 不发布。MDS 已保证冻结/生效版本不可原地改
 * （改动一律 copy 新版本），故 MES 按 (flow_code, flow_version) 投影即等效版本快照，
 * 所有版本投影永久保留，在制 Lot 按「旧批旧路线」执行。</p>
 *
 * <p><b>MQ 未装配时 no-op</b>：ObjectProvider 而非 NoOp bean（@ConditionalOnMissingBean 坑）。
 * 调用方必须在 @Transactional 内（outbox 硬约束）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FlowGraphEventPublisher {

    public static final String TOPIC = "mds.flow.changed";
    public static final String TYPE = "FLOW_GRAPH_CHANGED";
    public static final String AGGREGATE_TYPE = "FLOW";
    public static final String STATE_ACTIVE = "ACTIVE";
    public static final String STATE_DISABLED = "DISABLED";

    private final ObjectProvider<OutboxIntegrationEventPublisher> outboxProvider;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;
    private final CimFlowStepRepository stepRepository;
    private final CimFlowEdgeRepository edgeRepository;

    /** 图节点载荷（跨域值对象：只传基本类型；字段与 mes_flow_step 投影列一一对应）。 */
    public record StepPayload(String stepId, Integer stepNo, String stepType,
                              String stepCode, String stepName, String operationCode,
                              String recipeRef, String equipType, Boolean holdPoint,
                              Integer qtimeMin, Integer qtimeMax) {
    }

    /** 图边载荷（P1 只投影不消费，为 P2 分支/返工免改契约）。 */
    public record EdgePayload(String fromStepId, String toStepId,
                              String edgeType, String conditionExpr) {
    }

    /** Flow 图变更载荷。DISABLED 时 steps/edges 为空列表。 */
    public record FlowGraphPayload(String eventId, String flowCode, Long flowVersion, String state,
                                   String flowName, String techCode,
                                   List<StepPayload> steps, List<EdgePayload> edges,
                                   String tenantId) {
    }

    /**
     * 结构化图发布（activate = ACTIVE 全图；disable = DISABLED 空 steps）。
     * 内部自查解析产物表（与调用方同事务）。
     */
    public void publish(CimFlow flow, String state) {
        long version = flow.getVersionNo() == null ? 1L : flow.getVersionNo();
        List<StepPayload> steps = List.of();
        List<EdgePayload> edges = List.of();
        if (STATE_ACTIVE.equals(state)) {
            steps = stepRepository.findByFlowIdAndDeletedFalseOrderByStepNoAsc(flow.getId()).stream()
                    .map(s -> new StepPayload(s.getNodeId(), s.getStepNo(), s.getStepType(),
                            s.getStepCode(), s.getStepName(), s.getOperationCode(),
                            s.getRecipeRef(), s.getEquipType(), Boolean.TRUE.equals(s.getHoldPoint()),
                            s.getQtimeMin(), s.getQtimeMax()))
                    .toList();
            edges = edgeRepository.findByFlowIdAndDeletedFalse(flow.getId()).stream()
                    .map(e -> new EdgePayload(e.getFromStepId(), e.getToStepId(),
                            e.getEdgeType(), e.getConditionExpr()))
                    .toList();
        }
        FlowGraphPayload payload = new FlowGraphPayload(
                idGenerator.nextId(), flow.getFlowCode(), version, state,
                flow.getFlowName(), flow.getTechCode(), steps, edges, flow.getTenantId());
        OutboxIntegrationEventPublisher outbox = outboxProvider.getIfAvailable();
        if (outbox == null) {
            log.debug("[flow-graph] MQ 未装配，跳过 outbox 发布: flow={} v{} state={}",
                    flow.getFlowCode(), version, state);
            return;
        }
        try {
            IntegrationEvent event = IntegrationEvent.builder()
                    .topic(TOPIC)
                    .type(TYPE)
                    .aggregateType(AGGREGATE_TYPE)
                    .aggregateId(flow.getFlowCode())
                    .version(version)
                    .payloadType(FlowGraphPayload.class.getName())
                    .payload(objectMapper.writeValueAsString(payload))
                    .headers(java.util.Map.of(
                            "tenantId", flow.getTenantId() == null ? "" : flow.getTenantId(),
                            "triggerRef", "FLOW_GRAPH:" + state))
                    .build();
            outbox.publish(event);
            log.info("[flow-graph] outbox 入队: flow={} v{} state={} steps={} edges={}",
                    flow.getFlowCode(), version, state, steps.size(), edges.size());
        } catch (Exception e) {
            // 序列化/落 outbox 失败 = 本次业务变更没下发，必须让事务回滚（fail-fast）
            throw new IllegalStateException(
                    "Flow 图发布事件失败: " + flow.getFlowCode() + " v" + version, e);
        }
    }
}
