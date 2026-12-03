package com.cim.mes.server.execution;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotStatus;
import com.cim.mes.server.order.domain.WorkOrderService;
import com.cim.mes.server.carrier.MesCarrierService;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 路线执行服务——四段事务 + Hold/Release 分权 + 批次完工（路线执行设计 §4）。
 *
 * <p><b>事务纪律</b>：所有事务写锁读 Lot（数量账/指针变更），锁序 Lot→WO 与订单域一致；
 * 校验链固定顺序（行业惯例）：批次属于本步 → Lot 状态/Hold → 路线生效 → 设备。
 * 履历经 {@link MesLotStepHistRecorder} 单点追加（五要素）。</p>
 *
 * <p><b>holdPoint 自动 Hold</b>（§4.2）：TrackOut 命中 MDS 步级 holdPoint 时，
 * Lot→HOLD 与 AUTO_HOLD 履历随<b>同一事务</b>落库——不抛异常（抛异常会回滚全部写，
 * 照载具 BindResult 裁决）。</p>
 *
 * <p><b>P1 线性推进</b>：指针按 step_no 顺序走 PROCESS/INSPECT 节点；目标步计算遇
 * DECISION/REWORK/SUBFLOW/SPLIT/MERGE 即 2004 守门（投影照收、执行时拦）。
 * 分支条件边 / 返工支路 / Q-time / 步末钩子均为 P2。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MesExecutionService {

    /** 可执行步类型（P1 线性推进的对象）。 */
    private static final List<String> EXECUTABLE_TYPES =
            List.of("PROCESS", "INSPECT");

    /** 设备执行态常量（E10 口径；TrackIn 硬门与自动切换用，设备执行域设计 §3.1/§3.2）。 */
    private static final String STATE_STANDBY = "SBY";
    private static final String STATE_PRODUCTIVE = "PRD";

    private final LotRepository lotRepository;
    private final WorkOrderService workOrderService;
    private final MesCarrierService carrierService;
    private final MesFlowStepRepository stepRepository;
    private final MesLotStepHistRepository histRepository;
    private final MesLotStepHistRecorder histRecorder;
    private final MesEquipmentRepository equipmentRepository;
    private final MesEquipmentHistRecorder equipmentHistRecorder;

    // ---------------------------------------------------------------- 查询

    /**
     * 执行上下文（PFI 只读预览）：当前步 + 下一站 + 完工可达性。
     * 指针未初始化时现算首站展示（不落库——落库发生在首次 MOVE_IN）。
     */
    @Transactional(readOnly = true)
    public ExecutionContext context(String lotNo) {
        Lot lot = require(lotNo);
        List<MesFlowStep> steps = stepsOf(lot);
        MesFlowStep current = currentStep(lot, steps);
        StepAdvance advance = current == null ? firstStepOrThrow(lot, steps) : advanceOf(lot, current);
        return new ExecutionContext(lot, current, advance);
    }

    public record ExecutionContext(Lot lot, MesFlowStep current, StepAdvance advance) {
    }

    /** 推进预览：下一站（null + atEnd=最后一步已过）或线性形态守门失败。 */
    public record StepAdvance(MesFlowStep next, boolean atEnd) {
    }

    // ---------------------------------------------------------------- 四段事务

    /** 进站：Lot 到达当前步（TRACK 前的现场报到）。 */
    @Transactional
    public Lot moveIn(String lotNo, String userId, String operationCode) {
        Lot lot = lockedLot(lotNo);
        requireReleasedNotHold(lot);
        MesFlowStep step = requireExecutableStep(lot);
        if (operationCode != null && !operationCode.equals(step.getOperationCode())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.stepMismatch", lotNo, operationCode);
        }
        requireCarrierBound(lot);
        if (StepState.TRACKED_IN.name().equals(lot.getStepState())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.alreadyTrackedIn", lotNo);
        }
        // 报工防重门（C6）：本步已 TRACK_OUT 说明已交过证据，重进站会重复报工——
        // 必须先出站流转（moveOut）推进指针或完工
        requireNotReported(lot, step);
        histRecorder.append(lot, step, StepEventType.MOVE_IN, userId,
                null, null, null, null, null, null, null, null);
        log.info("[mes-exec] MOVE_IN lot={} step={} op={}",
                lotNo, step.getStepCode(), step.getOperationCode());
        return lot;
    }

    /** 上机：设备校验链收口（设备执行域设计 §3.1）+ Recipe 取投影缺省可覆盖。 */
    @Transactional
    public Lot trackIn(String lotNo, TrackInReq req, String userId) {
        Lot lot = lockedLot(lotNo);
        MesFlowStep step = requireExecutableStep(lot);
        requireReleasedNotHold(lot);
        requireCarrierBound(lot);
        if (req == null || req.eqpId() == null || req.eqpId().isBlank()) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.execution.eqpRequired");
        }
        requireMoveInDone(lot, step);
        // 报工防重门（C6）：trackIn 同样受本步 TRACK_OUT 履历拦截（防 trackOut 后重入上机）
        requireNotReported(lot, step);
        // —— 设备校验链（锁序 Lot → Equipment，无反向环）——
        MesEquipment eqp = equipmentRepository.findForUpdateByEquipmentCode(req.eqpId())
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.execution.eqpNotFound", req.eqpId()));
        if (!MesEquipmentProjectionService.STATE_ACTIVE.equals(eqp.getState())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.eqpDisabled", req.eqpId());
        }
        if (!STATE_STANDBY.equals(eqp.getStateCode())) {
            // 行业硬门：仅 SBY 可上机（报当前态帮助定位）
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.eqpNotStandby", req.eqpId(), eqp.getStateCode());
        }
        lotRepository.findByTrackInEqpIdAndStepStateAndIdNotAndDeletedFalse(
                        req.eqpId(), StepState.TRACKED_IN.name(), lot.getId())
                .stream().findFirst()
                .ifPresent(occupied -> {
                    throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                            "mes.biz.execution.eqpOccupied", req.eqpId(), occupied.getLotNo());
                });
        String recipe = req.recipeId() != null && !req.recipeId().isBlank()
                ? req.recipeId() : step.getRecipeRef();
        lot.setStepState(StepState.TRACKED_IN.name());
        lot.setTrackInEqpId(req.eqpId());
        lot.setTrackInChamberId(req.chamberId());
        lot.setTrackInAt(LocalDateTime.now());
        lot.setEquipmentId(req.eqpId());
        lot.setChamberId(req.chamberId());
        if (recipe != null) {
            lot.setRecipeId(recipe);
        }
        lotRepository.save(lot);
        // 设备随事务自动 SBY→PRD + 履历（异常整体回滚，副作用同事务）
        String fromState = eqp.getStateCode();
        eqp.setStateCode(STATE_PRODUCTIVE);
        equipmentRepository.save(eqp);
        equipmentHistRecorder.append(eqp.getEquipmentCode(), fromState, STATE_PRODUCTIVE,
                null, "lot:" + lotNo, MesEquipmentHistRecorder.SOURCE_TRACK_IN);
        histRecorder.append(lot, step, StepEventType.TRACK_IN, userId,
                req.eqpId(), req.chamberId(), recipe, req.recipeVersion(),
                req.paramJson(), null, null, null);
        log.info("[mes-exec] TRACK_IN lot={} step={} eqp={}", lotNo, step.getStepCode(), req.eqpId());
        return lot;
    }

    /** 下机报工：交证据（良/废/报废原因/参数）+ 五要素落履历；holdPoint 同事务自动 Hold。 */
    @Transactional
    public Lot trackOut(String lotNo, TrackOutReq req, String userId) {
        Lot lot = lockedLot(lotNo);
        MesFlowStep step = requireExecutableStep(lot);
        requireReleasedNotHold(lot);
        if (!StepState.TRACKED_IN.name().equals(lot.getStepState())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.notTrackedIn", lotNo);
        }
        if (req == null || (req.qtyGood() == null && req.qtyScrap() == null)
                || (req.qtyGood() != null && req.qtyGood().signum() < 0)
                || (req.qtyScrap() != null && req.qtyScrap().signum() < 0)
                || (req.qtyGood() == null && req.qtyScrap() != null && req.qtyScrap().signum() == 0)
                || (req.qtyScrap() == null && req.qtyGood() != null && req.qtyGood().signum() == 0)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.execution.qtyRequired");
        }
        BigDecimal good = req.qtyGood() == null ? BigDecimal.ZERO : req.qtyGood();
        BigDecimal scrap = req.qtyScrap() == null ? BigDecimal.ZERO : req.qtyScrap();
        if (good.add(scrap).signum() <= 0) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.execution.qtyRequired");
        }
        if (req.qtyScrap() != null && req.qtyScrap().signum() > 0
                && (req.scrapReason() == null || req.scrapReason().isBlank())) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.execution.scrapReasonRequired");
        }
        // 数量分账口径（线性多步流）：良品是每步独立的过程量（每步都过全量片），
        // **报废才是累计账**（不可恢复损失）——累计报废不得超出批次总量；
        // qtyCompleted 是完工量，在 complete 时统一置 qty - 累计报废。
        BigDecimal scrapRemain = lot.getQty().subtract(lot.getQtyScrapped());
        if (scrap.compareTo(scrapRemain) > 0) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.qtyExceeded", lotNo, scrapRemain);
        }
        String recipe = req.recipeId() != null && !req.recipeId().isBlank()
                ? req.recipeId() : lot.getRecipeId();

        // 写账：报废累计；步级良/废数量入履历（五要素）
        lot.setQtyScrapped(lot.getQtyScrapped().add(scrap));
        lot.setStepState(StepState.IDLE.name());
        lotRepository.save(lot);
        histRecorder.append(lot, step, StepEventType.TRACK_OUT, userId,
                lot.getTrackInEqpId(), lot.getTrackInChamberId(), recipe, req.recipeVersion(),
                req.paramJson(), good, scrap, req.scrapReason());

        // 设备随事务自动 PRD→SBY + 履历（行业口径；设备已非 PRD（如 MDS 人工改走）则不动不记）
        equipmentRepository.findByEquipmentCodeAndDeletedFalse(lot.getTrackInEqpId())
                .filter(e -> STATE_PRODUCTIVE.equals(e.getStateCode()))
                .ifPresent(e -> {
                    e.setStateCode(STATE_STANDBY);
                    equipmentRepository.save(e);
                    equipmentHistRecorder.append(e.getEquipmentCode(), STATE_PRODUCTIVE,
                            STATE_STANDBY, null, "lot:" + lotNo,
                            MesEquipmentHistRecorder.SOURCE_TRACK_OUT);
                });

        // 步末自动 Hold：随同一事务落库（不抛异常——抛了会把上面全部回滚）
        if (Boolean.TRUE.equals(step.getHoldPoint())) {
            lot.setStatus(LotStatus.HOLD);
            lot.setHoldReason("holdPoint:" + step.getStepCode());
            lotRepository.save(lot);
            histRecorder.append(lot, step, StepEventType.AUTO_HOLD, userId,
                    lot.getTrackInEqpId(), lot.getTrackInChamberId(), recipe, null,
                    null, null, null, null);
            log.info("[mes-exec] AUTO_HOLD lot={} step={}（MDS holdPoint）", lotNo, step.getStepCode());
        }
        log.info("[mes-exec] TRACK_OUT lot={} step={} good={} scrap={}",
                lotNo, step.getStepCode(), good, scrap);
        return lot;
    }

    /** 出站流转：指针前移到下一可执行步（线性形态守门）。 */
    @Transactional
    public Lot moveOut(String lotNo, String userId) {
        Lot lot = lockedLot(lotNo);
        MesFlowStep step = requireExecutableStep(lot);
        requireReleasedNotHold(lot);
        if (StepState.TRACKED_IN.name().equals(lot.getStepState())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.trackOutFirst", lotNo);
        }
        requireTrackOutDone(lot, step);
        StepAdvance advance = advanceOf(lot, step);
        if (advance.atEnd() || advance.next() == null) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.completeInstead", lotNo);
        }
        lot.setCurrentOperationCode(advance.next().getOperationCode());
        // 出站即离开本步：清在机痕迹（track_in_* 只描述「当前在机」状态，设备/载具
        // 互斥账靠 step_state 守门，这里清字段防跨步残留脏数据）
        clearTrackInResidue(lot);
        lotRepository.save(lot);
        histRecorder.append(lot, step, StepEventType.MOVE_OUT, userId,
                null, null, null, null, null, null, null, null);
        log.info("[mes-exec] MOVE_OUT lot={} {}→{}", lotNo, step.getOperationCode(),
                advance.next().getOperationCode());
        return lot;
    }

    /** 批次完工：最后一步已报工，全部数量有归宿（良 = qty - 累计报废）。 */
    @Transactional
    public Lot complete(String lotNo, String userId) {
        Lot lot = lockedLot(lotNo);
        MesFlowStep step = requireExecutableStep(lot);
        requireReleasedNotHold(lot);
        StepAdvance advance = advanceOf(lot, step);
        if (!advance.atEnd() && advance.next() != null) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.notLastStep", lotNo);
        }
        requireTrackOutDone(lot, step);
        LotStatus from = lot.getStatus();
        lot.setStatus(LotStatus.COMPLETED);
        lot.setQtyCompleted(lot.getQty().subtract(lot.getQtyScrapped()));
        lot.setCompletedAt(LocalDateTime.now());
        lot.setStepState(StepState.IDLE.name());
        clearTrackInResidue(lot);
        lotRepository.save(lot);
        histRecorder.append(lot, step, StepEventType.COMPLETE, userId,
                null, null, null, null, null, null, null, null);
        // 载具终态自动解绑（收口联动 §A3）：载具回 DIRTY 进清洗闭环，不再依赖人工解绑
        carrierService.unbindForLot(lotNo);
        // 工单完工投影（收口联动 §A1）：本工单全部批次终态即自动收口并回写生产订单
        workOrderService.closeIfAllLotsTerminal(lot.getWorkOrderNo());
        log.info("[mes-exec] COMPLETE lot={} from={}", lotNo, from);
        return lot;
    }

    // ---------------------------------------------------------------- Hold / Release（分权）

    /** 暂停：任意持有执行权限者（Controller 门 mes:execution:operate）。 */
    @Transactional
    public Lot hold(String lotNo, String reason, String userId) {
        Lot lot = lockedLot(lotNo);
        if (lot.getStatus() == LotStatus.COMPLETED || lot.getStatus() == LotStatus.CANCELLED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.holdNotAllowed", lotNo);
        }
        LotStatus from = lot.getStatus();
        lot.setStatus(LotStatus.HOLD);
        lot.setHoldReason(reason);
        lotRepository.save(lot);
        MesFlowStep step = currentStepOrNull(lot);
        histRecorder.append(lot, step, StepEventType.HOLD, userId,
                null, null, null, null, null, null, null, null);
        log.info("[mes-exec] HOLD lot={} {}→{} reason={}", lotNo, from, LotStatus.HOLD, reason);
        return lot;
    }

    /** 放行：独立权限 mes:execution:release（Lot-Step 分权，P2 备忘第 4 条）。 */
    @Transactional
    public Lot releaseHold(String lotNo, String userId) {
        Lot lot = lockedLot(lotNo);
        if (lot.getStatus() != LotStatus.HOLD) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.notHold", lotNo);
        }
        lot.setStatus(LotStatus.RELEASED);
        lot.setHoldReason(null);
        lotRepository.save(lot);
        MesFlowStep step = currentStepOrNull(lot);
        histRecorder.append(lot, step, StepEventType.RELEASE, userId,
                null, null, null, null, null, null, null, null);
        log.info("[mes-exec] RELEASE lot={}（{} 放行）", lotNo, userId);
        return lot;
    }

    // ---------------------------------------------------------------- 内部

    /** 写锁读（指针/数量账事务的统一入口）。 */
    private Lot lockedLot(String lotNo) {
        return lotRepository.findForUpdateByLotNo(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.lot.notFound", lotNo));
    }

    private Lot require(String lotNo) {
        return lotRepository.findByLotNoAndDeletedFalse(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.lot.notFound", lotNo));
    }

    private void requireReleasedNotHold(Lot lot) {
        if (lot.getStatus() != LotStatus.RELEASED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.lotStatusInvalid", lot.getLotNo(), lot.getStatus());
        }
    }

    private void requireCarrierBound(Lot lot) {
        if (lot.getCarrierId() == null || lot.getCarrierId().isBlank()) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.carrierRequired", lot.getLotNo());
        }
    }

    private void requireMoveInDone(Lot lot, MesFlowStep step) {
        if (!histRepository.existsByLotNoAndOperationCodeAndEventTypeAndDeletedFalse(
                lot.getLotNo(), step.getOperationCode(), StepEventType.MOVE_IN)) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.moveInFirst", lot.getLotNo());
        }
    }

    private void requireTrackOutDone(Lot lot, MesFlowStep step) {
        if (!histRepository.existsByLotNoAndOperationCodeAndEventTypeAndDeletedFalse(
                lot.getLotNo(), step.getOperationCode(), StepEventType.TRACK_OUT)) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.execution.trackOutMissing", lot.getLotNo());
        }
    }

    /** 报工防重门：本步已有 TRACK_OUT 履历 = 证据已交，重进站/重上机都会重复报工。 */
    private void requireNotReported(Lot lot, MesFlowStep step) {
        if (histRepository.existsByLotNoAndOperationCodeAndEventTypeAndDeletedFalse(
                lot.getLotNo(), step.getOperationCode(), StepEventType.TRACK_OUT)) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.stepReported", lot.getLotNo());
        }
    }

    /** 清在机痕迹（track_in_* 只描述「当前在机」；出站/完工/作废后即为残留脏数据）。 */
    private static void clearTrackInResidue(Lot lot) {
        lot.setTrackInEqpId(null);
        lot.setTrackInChamberId(null);
        lot.setTrackInAt(null);
    }

    /** 版本图（按 Lot 引用的 flowCode+flowVersion 精确取——旧批旧路线）。 */
    private List<MesFlowStep> stepsOf(Lot lot) {
        if (lot.getFlowCode() == null) {
            throw BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.execution.flowMissing", lot.getLotNo());
        }
        return stepRepository.findByFlowCodeAndFlowVersionAndDeletedFalseOrderByStepNoAsc(
                lot.getFlowCode(), lot.getFlowVersion());
    }

    /** 当前步：指针 operationCode 对齐投影行（找不到 = 指针失效/投影缺失）。 */
    private MesFlowStep currentStep(Lot lot, List<MesFlowStep> steps) {
        return currentStepOrNull(lot, steps);
    }

    private MesFlowStep currentStepOrNull(Lot lot) {
        return currentStepOrNull(lot, stepsOf(lot));
    }

    private MesFlowStep currentStepOrNull(Lot lot, List<MesFlowStep> steps) {
        if (lot.getCurrentOperationCode() == null) {
            return null;
        }
        return steps.stream()
                .filter(s -> EXECUTABLE_TYPES.contains(s.getStepType()))
                .filter(s -> lot.getCurrentOperationCode().equals(s.getOperationCode()))
                .findFirst()
                .orElseThrow(() -> BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                        "mes.biz.execution.pointerInvalid", lot.getLotNo(), lot.getCurrentOperationCode()));
    }

    /** 当前可执行步（事务校验用）：指针必须已定位。 */
    private MesFlowStep requireExecutableStep(Lot lot) {
        if (lot.getCurrentOperationCode() == null) {
            ensurePointer(lot);
        }
        MesFlowStep step = currentStepOrNull(lot);
        if (step == null) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.pointerMissing", lot.getLotNo());
        }
        return step;
    }

    /**
     * 首步定位（首次事务 / 指针缺失时落库）：step_no 最小的可执行步。
     * 无可执行步 = 投影图形态不满足 P1 线性假设，2004。
     */
    private void ensurePointer(Lot lot) {
        if (lot.getCurrentOperationCode() != null) {
            return;
        }
        StepAdvance first = firstStepOrThrow(lot, stepsOf(lot));
        lot.setCurrentOperationCode(first.next().getOperationCode());
        lotRepository.save(lot);
        log.info("[mes-exec] 首步定位 lot={} → {}", lot.getLotNo(), first.next().getOperationCode());
    }

    /** 首站：step_no 最小的可执行步；无可执行步报错。 */
    private StepAdvance firstStepOrThrow(Lot lot, List<MesFlowStep> steps) {
        MesFlowStep first = steps.stream()
                .filter(s -> EXECUTABLE_TYPES.contains(s.getStepType()))
                .findFirst()
                .orElseThrow(() -> BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                        "mes.biz.execution.flowNotLinear", lot.getFlowCode()));
        return new StepAdvance(first, false);
    }

    /**
     * 线性推进（PFI）：当前步之后 step_no 升序第一个节点——
     * PROCESS/INSPECT = 下一站；END = 已到最后（可完工）；其余类型 = P1 不支持形态 2004。
     */
    private StepAdvance advanceOf(Lot lot, MesFlowStep current) {
        List<MesFlowStep> after = stepsOf(lot).stream()
                .filter(s -> s.getStepNo() != null && current.getStepNo() != null
                        && s.getStepNo() > current.getStepNo())
                .toList();
        if (after.isEmpty()) {
            // 图保证 START 沿 MAIN 可达 END；线性序里当前步后无节点 = 图形态异常
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                    "mes.biz.execution.flowNotLinear", lot.getFlowCode());
        }
        MesFlowStep first = after.get(0);
        if (EXECUTABLE_TYPES.contains(first.getStepType())) {
            return new StepAdvance(first, false);
        }
        if ("END".equals(first.getStepType())) {
            return new StepAdvance(null, true);
        }
        // DECISION/REWORK/SUBFLOW/SPLIT/MERGE：P1 不支持（投影照收、执行时守门）
        throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                "mes.biz.execution.flowNotLinear", lot.getFlowCode());
    }

    /** TrackIn 请求。 */
    public record TrackInReq(String eqpId, String chamberId, String recipeId,
                             String recipeVersion, String paramJson) {
    }

    /** TrackOut 报工请求（交证据）。 */
    public record TrackOutReq(BigDecimal qtyGood, BigDecimal qtyScrap, String scrapReason,
                              String recipeId, String recipeVersion, String paramJson) {
    }
}
