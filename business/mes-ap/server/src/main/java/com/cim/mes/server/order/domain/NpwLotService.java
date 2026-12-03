package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.carrier.MesCarrierService;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * NPW 批次领域服务（人工建批 / 作废留痕）。
 *
 * <p>与产品批次共用 Lot 表、履历、载具与编号规则，但数量账完全独立：
 * ①Σ NPW Lot.qty ≤ 片源批次 qty_available（对片源加写锁防并发超建）；
 * ②不挂工单、不占生产订单数量、不回传 ERP；
 * ③取消只置 CANCELLED、同事务归还片源可用片数、追加不可篡改履历，
 * 已发放到机台使用或已有完工/报废数量的批次不允许取消。</p>
 */
@Service
@RequiredArgsConstructor
public class NpwLotService {

    private final LotRepository lotRepository;
    private final NpwSourceLotRepository sourceRepository;
    private final MesCarrierService carrierService;
    private final LotEventRecorder eventRecorder;
    private final IdGenerator idGenerator;

    /** 人工建批：片源必须可用，占用量不得超过其可用片数。 */
    @Transactional
    public Lot create(NpwLotCommand cmd) {
        // 写锁覆盖「查可用 → 建批 → 回写」整段，并发建批不会同时越过片源可用片数
        NpwSourceLot source = sourceRepository.findForUpdateBySourceLotNo(cmd.sourceLotNo())
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.npw.sourceNotFound", cmd.sourceLotNo()));
        if (source.getStatus() != NpwSourceStatus.AVAILABLE) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.npw.sourceUnavailable", cmd.sourceLotNo());
        }
        BigDecimal pending = source.getQtyAvailable();
        if (cmd.qty() == null || cmd.qty().signum() <= 0 || cmd.qty().compareTo(pending) > 0) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.npw.qtyExceeded", cmd.sourceLotNo());
        }
        NpwType type = cmd.npwType() == null ? source.getNpwType() : cmd.npwType();

        String id = idGenerator.nextId();
        Lot lot = new Lot();
        lot.setId(id);
        lot.setLotNo("NPL-" + id);
        lot.setLotClass(LotClass.NPW);
        lot.setLotType(mapLotType(type));
        lot.setNpwType(type);
        lot.setNpwStage(NpwStage.WAIT_INUSE);
        lot.setTriggerType(cmd.triggerType() == null ? NpwTriggerType.MANUAL : cmd.triggerType());
        lot.setRequester(cmd.requester());
        lot.setPurpose(cmd.purpose());
        lot.setEquipmentId(cmd.equipmentId());
        lot.setChamberId(cmd.chamberId());
        lot.setRecipeId(cmd.recipeId());
        lot.setRecipeVersion(cmd.recipeVersion());
        lot.setSourceLotNo(source.getSourceLotNo());
        lot.setQty(cmd.qty());
        lot.setQtyAvailable(cmd.qty());
        lot.setUom(source.getUom());
        lot.setCarrierId(cmd.carrierId() == null ? source.getCarrierId() : cmd.carrierId());
        lot.setSlotCount(cmd.slotCount() == null ? source.getSlotCount() : cmd.slotCount());
        lot.setStatus(LotStatus.CREATED);
        lot.setRemark(cmd.remark());
        lotRepository.save(lot);

        recordUsage(source, cmd.qty().negate());
        eventRecorder.append(lot, LotEvent.CREATE, null, LotStatus.CREATED,
                cmd.qty(), null, cmd.traceId());
        return lot;
    }

    /** 发放到机台：CREATED → RELEASED，标记 IN_USE；占用数量在建批时已记，不重复计账。 */
    @Transactional
    public Lot release(String lotNo) {
        // 写锁读：发放与作废并发时基于最新账面守门（锁纪律与产品批次一致）
        Lot lot = requireNpwForUpdate(lotNo);
        if (lot.getStatus() != LotStatus.CREATED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.lot.statusInvalid", lotNo);
        }
        LotStatus from = lot.getStatus();
        lot.setStatus(LotStatus.RELEASED);
        lot.setNpwStage(NpwStage.IN_USE);
        lot.setInUseAt(LocalDateTime.now());
        lotRepository.save(lot);
        eventRecorder.append(lot, LotEvent.RELEASE, from, LotStatus.RELEASED,
                BigDecimal.ZERO, null, null);
        return lot;
    }

    /**
     * 作废批次：置 CANCELLED，同事务归还片源可用片数，追加 CANCEL 履历。
     * 已进入 IN_USE（含发放到机台）或已有完工/报废数量的批次不可取消——
     * 发生过的事实不能因一次点击被抹掉。
     */
    @Transactional
    public Lot cancel(String lotNo, String reason) {
        // 写锁读：与发放/建批并发时基于最新账面守门
        Lot lot = requireNpwForUpdate(lotNo);
        if (lot.getStatus() != LotStatus.CREATED
                || lot.getNpwStage() == NpwStage.IN_USE
                || lot.getQtyCompleted().signum() > 0 || lot.getQtyScrapped().signum() > 0) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.npw.cancelInvalid", lotNo);
        }
        LotStatus from = lot.getStatus();
        lot.setStatus(LotStatus.CANCELLED);
        lot.setNpwStage(NpwStage.SCRAPPED);
        lot.setCancelReason(reason);
        lot.setCancelledAt(LocalDateTime.now());
        lot.setQtyAvailable(BigDecimal.ZERO);
        lotRepository.save(lot);

        // 载具终态自动解绑（收口联动；Lot→Carrier→Source 锁序，无反向环）
        carrierService.unbindForLot(lotNo);
        NpwSourceLot source = sourceRepository.findForUpdateBySourceLotNo(lot.getSourceLotNo())
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.npw.sourceNotFound", lot.getSourceLotNo()));
        recordUsage(source, lot.getQty());
        eventRecorder.append(lot, LotEvent.CANCEL, from, LotStatus.CANCELLED,
                lot.getQty().negate(), reason, null);
        return lot;
    }

    /** 单点回写片源库存账，并同步 AVAILABLE / EXHAUSTED 状态。 */
    private void recordUsage(NpwSourceLot source, BigDecimal delta) {
        BigDecimal next = source.getQtyAvailable().add(delta);
        if (next.signum() < 0 || next.compareTo(source.getQtyTotal()) > 0) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.npw.qtyExceeded", source.getSourceLotNo());
        }
        source.setQtyAvailable(next);
        source.setStatus(next.signum() > 0 ? NpwSourceStatus.AVAILABLE : NpwSourceStatus.EXHAUSTED);
        sourceRepository.save(source);
    }

    /** NPW 批次类型与 LotType 对齐：SOURCE / DUMMY 不计良率，沿用 DUMMY；其余 MONITOR。 */
    private static LotType mapLotType(NpwType npwType) {
        return switch (npwType) {
            case SOURCE, DUMMY -> LotType.DUMMY;
            default -> LotType.MONITOR;
        };
    }

    @Transactional(readOnly = true)
    public Lot requireNpw(String lotNo) {
        Lot lot = lotRepository.findByLotNoAndDeletedFalse(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.lot.notFound", lotNo));
        if (lot.getLotClass() != LotClass.NPW) {
            throw BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.npw.notFound", lotNo);
        }
        return lot;
    }

    /** 写锁读 + NPW 类别守门（发放/作废等写事务的统一入口）。 */
    @Transactional
    public Lot requireNpwForUpdate(String lotNo) {
        Lot lot = lotRepository.findForUpdateByLotNo(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.lot.notFound", lotNo));
        if (lot.getLotClass() != LotClass.NPW) {
            throw BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.npw.notFound", lotNo);
        }
        return lot;
    }

    @Transactional(readOnly = true)
    public List<Lot> list() {
        return lotRepository.findByLotClassAndDeletedFalseOrderByCreateTimeDesc(LotClass.NPW);
    }

    @Transactional(readOnly = true)
    public List<LotEvent> listEvents(String lotNo) {
        requireNpw(lotNo);
        return eventRecorder.events(lotNo);
    }
}
