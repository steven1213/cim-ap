package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.carrier.MesCarrierService;
import com.cim.mes.server.execution.StepState;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 批次领域服务（人工建批 / 发放 / 作废留痕）。
 *
 * <p>三条不变量与工单一脉相承：①Σ Lot.qty ≤ WO.qty_released（对工单加写锁防并发超建）；
 * ②排程时间必须成对且完整落在工单窗口内；③取消只回退数量并留 CANCELLED 轨迹，
 * 已完工/已报废的批次是执行事实，不允许取消。</p>
 */
@Service
@RequiredArgsConstructor
public class LotService {

    private final LotRepository repository;
    private final WorkOrderRepository workOrderRepository;
    private final WorkOrderService workOrderService;
    private final ProductOrderService productOrderService;
    private final MesCarrierService carrierService;
    private final LotEventRecorder eventRecorder;
    private final IdGenerator idGenerator;

    /** 建批：工单必须已发工，占用量不得超出已发工数量，窗口必须落在工单窗口内。 */
    @Transactional
    public Lot create(LotCommand cmd) {
        // 写锁覆盖「查待占量 → 建批 → 回写」整段，并发建批不会同时越过工单已发工数
        WorkOrder wo = workOrderRepository.findForUpdateByWorkOrderNo(cmd.workOrderNo())
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.workOrder.notFound", cmd.workOrderNo()));
        if (wo.getStatus() != WorkOrderStatus.RELEASED && wo.getStatus() != WorkOrderStatus.RUNNING) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.lot.workOrderNotReleased", cmd.workOrderNo());
        }
        BigDecimal pending = wo.getQtyReleased().subtract(wo.getQtyLotAssigned());
        if (cmd.qty() == null || cmd.qty().signum() <= 0 || cmd.qty().compareTo(pending) > 0) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.lot.qtyExceeded", cmd.workOrderNo());
        }
        validateWindow(wo, cmd.scheduledStart(), cmd.scheduledEnd());

        ProductOrder order = productOrderService.requireById(wo.getProductOrderId());
        String id = idGenerator.nextId();
        Lot lot = new Lot();
        lot.setId(id);
        lot.setLotNo("LOT-" + id);
        lot.setLotClass(LotClass.PRODUCT);
        lot.setLotType(cmd.lotType() == null ? LotType.PRODUCTION : cmd.lotType());
        lot.setWorkOrderId(wo.getId());
        lot.setWorkOrderNo(wo.getWorkOrderNo());
        lot.setProductOrderNo(order.getOrderNo());
        lot.setProductCode(order.getProductCode());
        lot.setProductVersion(order.getProductVersion());
        lot.setFlowCode(wo.getFlowCode());
        lot.setFlowVersion(wo.getFlowVersion());
        lot.setQty(cmd.qty());
        lot.setUom(cmd.uom() == null || cmd.uom().isBlank() ? order.getUom() : cmd.uom());
        lot.setCarrierId(cmd.carrierId());
        lot.setSlotCount(cmd.slotCount());
        lot.setStatus(LotStatus.CREATED);
        lot.setScheduledStartAt(cmd.scheduledStart());
        lot.setScheduledEndAt(cmd.scheduledEnd());
        lot.setRemark(cmd.remark());
        repository.save(lot);

        workOrderService.recordLot(wo.getWorkOrderNo(), cmd.qty());
        append(lot, LotEvent.CREATE, null, LotStatus.CREATED, cmd.qty(), null, cmd.traceId());
        return lot;
    }

    /** 发放批次：CREATED → RELEASED，占用数量在建批时已记，不重复计账。 */
    @Transactional
    public Lot release(String lotNo) {
        // 写锁读：发工即写指针上下文与 WO 投影，延续数量账写锁纪律（路线执行设计 §4.1）
        Lot lot = repository.findForUpdateByLotNo(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.lot.notFound", lotNo));
        if (lot.getStatus() != LotStatus.CREATED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.lot.statusInvalid", lotNo);
        }
        lot.setStatus(LotStatus.RELEASED);
        lot.setReleasedAt(LocalDateTime.now());
        repository.save(lot);
        append(lot, LotEvent.RELEASE, LotStatus.CREATED, LotStatus.RELEASED,
                BigDecimal.ZERO, null, null);
        // WO 状态投影：首个批次发工 → WO 自动 RUNNING（WO 状态是 Lot 数据的投影，非人工输入）
        workOrderService.markRunningIfReleased(lot.getWorkOrderNo());
        return lot;
    }

    /**
     * 作废批次：状态置 CANCELLED，占用数量同事务退回工单，并追加不可篡改履历。
     * 已发放批次不允许"回到未发放"——发生过的事实不能因一次点击被抹掉。
     *
     * <p>锁纪律与执行域统一（写锁读）：作废与过站/报工并发时基于最新账面守门。
     * 在机批次（TRACKED_IN）是设备互斥占用账，作废会让设备悬挂 PRD——必须先下机报工。</p>
     */
    @Transactional
    public Lot cancel(String lotNo, String reason) {
        Lot lot = repository.findForUpdateByLotNo(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.lot.notFound", lotNo));
        if (lot.getStatus() == LotStatus.COMPLETED || lot.getStatus() == LotStatus.CANCELLED
                || lot.getQtyCompleted().signum() > 0 || lot.getQtyScrapped().signum() > 0) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.lot.cancelInvalid", lotNo);
        }
        if (lot.getStepState() != null && StepState.TRACKED_IN.name().equals(lot.getStepState())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.lot.cancelTrackedIn", lotNo);
        }
        LotStatus from = lot.getStatus();
        lot.setStatus(LotStatus.CANCELLED);
        lot.setCancelReason(reason);
        lot.setCancelledAt(LocalDateTime.now());
        lot.setTrackInEqpId(null);
        lot.setTrackInChamberId(null);
        lot.setTrackInAt(null);
        repository.save(lot);

        // 载具终态自动解绑（收口联动）：作废批次释放载具回清洗闭环（Lot→Carrier 锁序）
        carrierService.unbindForLot(lotNo);
        workOrderService.recordLot(lot.getWorkOrderNo(), lot.getQty().negate());
        append(lot, LotEvent.CANCEL, from, LotStatus.CANCELLED,
                lot.getQty().negate(), reason, null);
        return lot;
    }

    private static void validateWindow(WorkOrder wo, LocalDateTime start, LocalDateTime end) {
        if (start == null && end == null) {
            return;
        }
        if (start == null || end == null || !start.isBefore(end)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.lot.windowInvalid");
        }
        LocalDateTime woStart = wo.getScheduledStartAt();
        LocalDateTime woEnd = wo.getScheduledEndAt();
        if (woStart == null || woEnd == null) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.lot.windowMissing", wo.getWorkOrderNo());
        }
        if (start.isBefore(woStart) || end.isAfter(woEnd)) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.lot.windowOutOfRange", wo.getWorkOrderNo());
        }
    }

    /** 履历只追加，不更新、不删除；写入口与 NPW 批次共用。 */
    private void append(Lot lot, String type, LotStatus from, LotStatus to,
                        BigDecimal delta, String reason, String traceId) {
        eventRecorder.append(lot, type, from, to, delta, reason, traceId);
    }

    @Transactional(readOnly = true)
    public Lot require(String lotNo) {
        return repository.findByLotNoAndDeletedFalse(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.lot.notFound", lotNo));
    }

    @Transactional(readOnly = true)
    public List<Lot> list() {
        return repository.findByDeletedFalseOrderByCreateTimeDesc();
    }

    @Transactional(readOnly = true)
    public List<Lot> listByWorkOrder(String workOrderNo) {
        WorkOrder wo = workOrderRepository.findByWorkOrderNoAndDeletedFalse(workOrderNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.workOrder.notFound", workOrderNo));
        return repository.findByWorkOrderIdAndDeletedFalse(wo.getId());
    }

    @Transactional(readOnly = true)
    public List<LotEvent> listEvents(String lotNo) {
        require(lotNo);
        return eventRecorder.events(lotNo);
    }
}
