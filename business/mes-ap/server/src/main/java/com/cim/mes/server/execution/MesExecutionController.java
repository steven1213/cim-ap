package com.cim.mes.server.execution;

import java.util.List;

import com.cim.auth.principal.CimUserPrincipal;
import com.cim.mes.server.console.MesPermissions;
import com.cim.mes.server.order.domain.Lot;
import com.cim.spring.support.web.Result;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * 路线执行端点（路线执行设计 §6）——四段事务 + Hold/Release 分权 + 履历查询。
 *
 * <p>权限三码：{@code mes:execution:view}（上下文/图/履历只读）、
 * {@code mes:execution:operate}（四段事务 + HOLD）、
 * {@code mes:execution:release}（放行独立权限——谁都能 Hold、指定职能 Release）。</p>
 */
@RestController
@RequestMapping("/api/v1/mes/execution")
@RequiredArgsConstructor
public class MesExecutionController {

    private final MesExecutionService executionService;
    private final MesLotStepHistRecorder histRecorder;

    // ---------------------------------------------------------------- 只读

    /** 执行上下文（当前步 + 下一站预览 PFI）。 */
    @GetMapping("/lots/{lotNo}/context")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_VIEW + "')")
    public Result<ContextView> context(@PathVariable String lotNo) {
        MesExecutionService.ExecutionContext ctx = executionService.context(lotNo);
        MesExecutionService.StepAdvance adv = ctx.advance();
        MesFlowStep next = adv.next();
        return Result.ok(new ContextView(
                toLotView(ctx.lot()),
                ctx.current() == null ? null : toStepView(ctx.current()),
                next == null ? null : toStepView(next),
                adv.atEnd()));
    }

    /** 履历时间线（倒序）。 */
    @GetMapping("/lots/{lotNo}/hist")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_VIEW + "')")
    public Result<List<HistView>> hist(@PathVariable String lotNo) {
        return Result.ok(histRecorder.eventsDesc(lotNo).stream().map(MesExecutionController::toHistView).toList());
    }

    // ---------------------------------------------------------------- 四段事务

    /** 进站。 */
    @PostMapping("/lots/{lotNo}/move-in")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_OPERATE + "')")
    public Result<LotView> moveIn(@PathVariable String lotNo,
                                  @RequestBody(required = false) MoveInReq req) {
        Lot lot = executionService.moveIn(lotNo, currentUserId(), req == null ? null : req.operationCode());
        return Result.ok(toLotView(lot));
    }

    /** 上机。 */
    @PostMapping("/lots/{lotNo}/track-in")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_OPERATE + "')")
    public Result<LotView> trackIn(@PathVariable String lotNo,
                                   @RequestBody(required = false) MesExecutionService.TrackInReq req) {
        return Result.ok(toLotView(executionService.trackIn(lotNo, req, currentUserId())));
    }

    /** 下机报工。 */
    @PostMapping("/lots/{lotNo}/track-out")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_OPERATE + "')")
    public Result<LotView> trackOut(@PathVariable String lotNo,
                                    @RequestBody(required = false) MesExecutionService.TrackOutReq req) {
        return Result.ok(toLotView(executionService.trackOut(lotNo, req, currentUserId())));
    }

    /** 出站流转。 */
    @PostMapping("/lots/{lotNo}/move-out")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_OPERATE + "')")
    public Result<LotView> moveOut(@PathVariable String lotNo) {
        return Result.ok(toLotView(executionService.moveOut(lotNo, currentUserId())));
    }

    /** 批次完工。 */
    @PostMapping("/lots/{lotNo}/complete")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_OPERATE + "')")
    public Result<LotView> complete(@PathVariable String lotNo) {
        return Result.ok(toLotView(executionService.complete(lotNo, currentUserId())));
    }

    // ---------------------------------------------------------------- Hold / Release（分权）

    /** 暂停（任意执行权限）。 */
    @PostMapping("/lots/{lotNo}/hold")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_OPERATE + "')")
    public Result<LotView> hold(@PathVariable String lotNo,
                                @RequestBody(required = false) HoldReq req) {
        return Result.ok(toLotView(executionService.hold(lotNo,
                req == null ? null : req.reason(), currentUserId())));
    }

    /** 放行（独立权限——Lot-Step 分权）。 */
    @PostMapping("/lots/{lotNo}/release")
    @PreAuthorize("hasAuthority('" + MesPermissions.EXECUTION_RELEASE + "')")
    public Result<LotView> releaseHold(@PathVariable String lotNo) {
        return Result.ok(toLotView(executionService.releaseHold(lotNo, currentUserId())));
    }

    // ---------------------------------------------------------------- 视图与辅助

    public record MoveInReq(String operationCode) {
    }

    public record HoldReq(String reason) {
    }

    public record LotView(String lotNo, String status, String stepState, String flowCode,
                          Long flowVersion, String currentOperationCode, String carrierId,
                          java.math.BigDecimal qty, java.math.BigDecimal qtyCompleted,
                          java.math.BigDecimal qtyScrapped, String holdReason,
                          String trackInEqpId, String trackInChamberId,
                          java.time.LocalDateTime trackInAt) {
    }

    public record StepView(Integer stepNo, String stepId, String stepType, String stepCode,
                           String stepName, String operationCode, String recipeRef,
                           String equipType, Boolean holdPoint) {
    }

    public record HistView(String lotNo, Integer stepNo, String operationCode, String stepName,
                           String eventType, String eqpId, String chamberId, String recipeId,
                           String userId, String paramJson, java.math.BigDecimal qtyGood,
                           java.math.BigDecimal qtyScrap, String scrapReason,
                           java.time.LocalDateTime occurredAt) {
    }

    public record ContextView(LotView lot, StepView current, StepView next, boolean atEnd) {
    }

    private static LotView toLotView(Lot lot) {
        return new LotView(lot.getLotNo(), lot.getStatus() == null ? null : lot.getStatus().name(),
                lot.getStepState(), lot.getFlowCode(), lot.getFlowVersion(),
                lot.getCurrentOperationCode(), lot.getCarrierId(),
                lot.getQty(), lot.getQtyCompleted(), lot.getQtyScrapped(), lot.getHoldReason(),
                lot.getTrackInEqpId(), lot.getTrackInChamberId(), lot.getTrackInAt());
    }

    private static StepView toStepView(MesFlowStep s) {
        return new StepView(s.getStepNo(), s.getStepId(), s.getStepType(), s.getStepCode(),
                s.getStepName(), s.getOperationCode(), s.getRecipeRef(), s.getEquipType(),
                s.getHoldPoint());
    }

    private static HistView toHistView(MesLotStepHist h) {
        return new HistView(h.getLotNo(), h.getStepNo(), h.getOperationCode(), h.getStepName(),
                h.getEventType() == null ? null : h.getEventType().name(), h.getEqpId(),
                h.getChamberId(), h.getRecipeId(), h.getUserId(), h.getParamJson(),
                h.getQtyGood(), h.getQtyScrap(), h.getScrapReason(), h.getOccurredAt());
    }

    /** 当前操作员（履历五要素之一；dev 态关认证时为 null）。 */
    private static String currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CimUserPrincipal p)) {
            return null;
        }
        return p.username();
    }
}
