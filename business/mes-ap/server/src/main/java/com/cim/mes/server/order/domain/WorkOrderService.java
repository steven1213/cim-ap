package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.execution.MesFlowStep;
import com.cim.mes.server.execution.MesFlowStepRepository;
import com.cim.mes.server.projection.MesMdProjection;
import com.cim.mes.server.projection.MesMdProjectionRepository;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import java.util.Objects;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 工单领域服务（P0：人工建单 / 发工 / 完工）。
 *
 * <p>数量守恒是本服务的核心不变量：工单数量不得超过订单待拆数量；
 * 完工数量只能由工单事务推进，订单汇总由
 * {@link ProductOrderService#recordWorkOrder} 同事务回写。</p>
 */
@Service
@RequiredArgsConstructor
public class WorkOrderService {

    private static final String DOMAIN_FLOW = "FLOW";
    private static final String FLOW_ACTIVE = "ACTIVE";

    private final WorkOrderRepository repository;
    private final LotRepository lotRepository;
    private final ProductOrderService productOrderService;
    private final MesMdProjectionRepository projectionRepository;
    /** Flow 图投影（版本锚点取图版本；execution 域只读依赖，无循环）。 */
    private final MesFlowStepRepository flowStepRepository;
    private final IdGenerator idGenerator;

    /** 创建工单：必须引用 ACTIVE 的 MDS Flow 投影，数量不得越界。 */
    @Transactional
    public WorkOrder create(String orderNo, String flowCode, BigDecimal qtyPlanned, String siteCode,
                            String areaCode, String bayCode, String stageCode,
                            LocalDateTime scheduledStart, LocalDateTime scheduledEnd) {
        // 写锁覆盖「查待拆数 → 扣占」整段，并发拆单不会同时越过订单总量
        ProductOrder order = productOrderService.requireForUpdate(orderNo);
        if (order.getStatus() != ProductOrderStatus.CONFIRMED
                && order.getStatus() != ProductOrderStatus.IN_PROGRESS) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.order.statusInvalid", orderNo);
        }
        BigDecimal pending = order.getQtyOrdered().subtract(order.getQtyAssigned());
        if (qtyPlanned == null || qtyPlanned.signum() <= 0 || qtyPlanned.compareTo(pending) > 0) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.order.qtyExceeded", orderNo);
        }
        validateSchedule(order, scheduledStart, scheduledEnd);
        MesMdProjection flow = projectionRepository
                .findFirstByDomainAndEntityCodeAndStateAndDeletedFalse(DOMAIN_FLOW, flowCode, FLOW_ACTIVE)
                .orElseThrow(() -> BizException.of(BizCode.PARAM_INVALID,
                        "mes.biz.order.flowNotActive", flowCode));

        // 路线版本锚点口径统一（路线执行设计 §2.1）：执行取图按 (flowCode, flowVersion)
        // 对齐结构化图投影的 MDS versionNo（业务版本，同 flowCode 只 activate 一次故唯一）；
        // 图投影缺失（MQ 未开/种子未落）时降级用 MD 投影 mdsVersion。
        Long flowVersion = flowStepRepository
                .findTopByFlowCodeAndDeletedFalseOrderByFlowVersionDesc(flowCode)
                .map(MesFlowStep::getFlowVersion)
                .orElse(flow.getMdsVersion());

        String id = idGenerator.nextId();
        WorkOrder wo = new WorkOrder();
        wo.setId(id);
        wo.setWorkOrderNo("WO-" + id);
        wo.setProductOrderId(order.getId());
        wo.setFlowCode(flowCode);
        wo.setFlowVersion(flowVersion);
        wo.setFlowProjectionId(flow.getId());
        // 订单已不持有 Site；工单站点由执行层显式传入，不回退到订单。
        wo.setSiteCode(siteCode);
        wo.setAreaCode(areaCode);
        wo.setBayCode(bayCode);
        wo.setStageCode(stageCode);
        wo.setQtyPlanned(qtyPlanned);
        wo.setStatus(WorkOrderStatus.CREATED);
        wo.setScheduledStartAt(scheduledStart);
        wo.setScheduledEndAt(scheduledEnd);
        repository.save(wo);

        productOrderService.recordWorkOrder(orderNo, qtyPlanned, BigDecimal.ZERO, BigDecimal.ZERO);
        return wo;
    }

    /**
     * 排程窗口守门：传入时间必须成对、先始后终，且完整落在生产订单的计划窗口内。
     * 订单没有计划窗口时不允许排程（交期不是排程窗口）。
     */
    private static void validateSchedule(ProductOrder order, LocalDateTime start, LocalDateTime end) {
        if (start == null && end == null) {
            return;
        }
        if (start == null || end == null || !start.isBefore(end)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.workOrder.windowInvalid");
        }
        LocalDateTime orderStart = order.getPlannedStartAt();
        LocalDateTime orderEnd = order.getPlannedEndAt();
        if (orderStart == null || orderEnd == null) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.workOrder.windowMissing", order.getOrderNo());
        }
        if (start.isBefore(orderStart) || end.isAfter(orderEnd)) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.workOrder.windowOutOfRange", order.getOrderNo());
        }
    }

    /** 发工：CREATED / SCHEDULED → RELEASED，释放计划数量进入在制。 */
    @Transactional
    public WorkOrder release(String workOrderNo) {
        WorkOrder wo = requireForUpdate(workOrderNo);
        if (wo.getStatus() != WorkOrderStatus.CREATED && wo.getStatus() != WorkOrderStatus.SCHEDULED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.workOrder.statusInvalid", workOrderNo);
        }
        wo.setStatus(WorkOrderStatus.RELEASED);
        wo.setQtyReleased(wo.getQtyPlanned());
        wo.setReleasedAt(LocalDateTime.now());
        repository.save(wo);
        return wo;
    }

    /**
     * WO 状态投影：首个批次发工时 RELEASED → RUNNING（路线执行设计 §5）。
     * <b>WO 状态是 Lot 数据的投影，不是输入</b>——本方法是唯一 RUNNING 写入点，
     * 不提供人工置 RUNNING 入口。幂等：非 RELEASED 状态不动。
     */
    @Transactional
    public void markRunningIfReleased(String workOrderNo) {
        WorkOrder wo = requireForUpdate(workOrderNo);
        if (wo.getStatus() == WorkOrderStatus.RELEASED) {
            wo.setStatus(WorkOrderStatus.RUNNING);
            repository.save(wo);
        }
    }

    /**
     * 工单完工投影（收口联动）：批次完工后由执行域调用——当本工单全部批次到达终态
     * （COMPLETED / CANCELLED）时，按 Σ批次完工/报废数量自动收口工单，并同事务回写生产订单。
     *
     * <p><b>WO 完工量是批次账的投影，不是人工输入</b>（与 RUNNING 同一投影纪律，原人工
     * 手填完工端点已删除）：作废批次贡献 0（其数量已退回占用账）；有批次仍在制时不动作，
     * 幂等可重入。锁序延续全域唯一：Lot（调用方已持）→ WO → PO。</p>
     */
    @Transactional
    public void closeIfAllLotsTerminal(String workOrderNo) {
        if (workOrderNo == null || workOrderNo.isBlank()) {
            return;
        }
        WorkOrder wo = requireForUpdate(workOrderNo);
        if (wo.getStatus() != WorkOrderStatus.RELEASED && wo.getStatus() != WorkOrderStatus.RUNNING) {
            return;
        }
        List<Lot> lots = lotRepository.findByWorkOrderIdAndDeletedFalse(wo.getId());
        if (lots.isEmpty()) {
            return;
        }
        boolean allTerminal = lots.stream().allMatch(l ->
                l.getStatus() == LotStatus.COMPLETED || l.getStatus() == LotStatus.CANCELLED);
        if (!allTerminal) {
            return;
        }
        BigDecimal done = lots.stream()
                .filter(l -> l.getStatus() == LotStatus.COMPLETED)
                .map(Lot::getQtyCompleted).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal scrap = lots.stream()
                .filter(l -> l.getStatus() == LotStatus.COMPLETED)
                .map(Lot::getQtyScrapped).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        wo.setQtyCompleted(done);
        wo.setQtyScrapped(scrap);
        wo.setStatus(WorkOrderStatus.COMPLETED);
        wo.setCompletedAt(LocalDateTime.now());
        repository.save(wo);

        // 工单持有的是订单聚合 id，不是 orderNo；按 id 取，避免误用 require(orderNo)
        ProductOrder order = productOrderService.requireById(wo.getProductOrderId());
        productOrderService.recordWorkOrder(order.getOrderNo(), BigDecimal.ZERO, done, scrap);
    }

    /**
     * 撤销工单：未收口的工单回到 CANCELLED，其占用数量同事务退回生产订单。
     * 已完工/已报废的工单是执行事实，不允许撤销；重复撤销也被状态机拒绝。
     * 写锁读：守门「批次占用」与「回退数量」必须基于最新账面，防并发快照覆盖丢账。
     */
    @Transactional
    public WorkOrder cancel(String workOrderNo) {
        WorkOrder wo = requireForUpdate(workOrderNo);
        if (wo.getStatus() == WorkOrderStatus.COMPLETED || wo.getStatus() == WorkOrderStatus.CANCELLED
                || wo.getQtyCompleted().signum() > 0 || wo.getQtyScrapped().signum() > 0) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.workOrder.cancelInvalid", workOrderNo);
        }
        // 批次是工单的执行事实：先撤销占用该工单的批次，才能撤销工单本身
        if (wo.getQtyLotAssigned().signum() > 0) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.workOrder.activeLots", workOrderNo);
        }
        wo.setStatus(WorkOrderStatus.CANCELLED);
        wo.setQtyReleased(BigDecimal.ZERO);
        repository.save(wo);

        ProductOrder order = productOrderService.requireById(wo.getProductOrderId());
        productOrderService.recordWorkOrder(order.getOrderNo(), wo.getQtyPlanned().negate(),
                BigDecimal.ZERO, BigDecimal.ZERO);
        return wo;
    }

    /**
     * 批次占用的唯一回写入口（与订单的 recordWorkOrder 同构）。
     * 创建批次记正数、取消批次记负数；越界与负数在这里做最后一道守门。
     */
    @Transactional
    public void recordLot(String workOrderNo, BigDecimal deltaAssigned) {
        WorkOrder wo = requireForUpdate(workOrderNo);
        BigDecimal next = wo.getQtyLotAssigned().add(deltaAssigned);
        if (next.signum() < 0 || next.compareTo(wo.getQtyReleased()) > 0) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.lot.qtyExceeded", workOrderNo);
        }
        wo.setQtyLotAssigned(next);
        repository.save(wo);
    }

    @Transactional(readOnly = true)
    public WorkOrder require(String workOrderNo) {
        return repository.findByWorkOrderNoAndDeletedFalse(workOrderNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.workOrder.notFound", workOrderNo));
    }

    /**
     * 修改工单数量账/状态的入口一律写锁读（P2 评审裁决：全字段快照覆盖会丢并发账）。
     * 全域锁序唯一：工单侧操作 锁 WO → 经 recordWorkOrder 锁 PO；
     * 订单侧操作（拆单）只锁 PO + 插入新 WO 行，不锁已有 WO——无反向环，无死锁。
     */
    @Transactional
    public WorkOrder requireForUpdate(String workOrderNo) {
        return repository.findForUpdateByWorkOrderNo(workOrderNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.workOrder.notFound", workOrderNo));
    }

    @Transactional(readOnly = true)
    public List<WorkOrder> list() {
        return repository.findByDeletedFalseOrderByCreateTimeDesc();
    }

    @Transactional(readOnly = true)
    public List<WorkOrder> listByOrder(String orderNo) {
        ProductOrder order = productOrderService.require(orderNo);
        return repository.findByProductOrderIdAndDeletedFalse(order.getId());
    }
}
