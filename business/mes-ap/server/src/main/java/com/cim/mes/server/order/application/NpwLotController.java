package com.cim.mes.server.order.application;

import java.util.List;

import com.cim.mes.server.console.MesPermissions;
import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotEvent;
import com.cim.mes.server.order.domain.NpwLotCommand;
import com.cim.mes.server.order.domain.NpwLotService;
import com.cim.mes.server.order.domain.NpwSourceLot;
import com.cim.mes.server.order.domain.NpwSourceLotRepository;
import com.cim.spring.support.web.Result;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * NPW 批次 API（人工建批 / 发放 / 作废留痕 / 履历 / 片源库存）。
 *
 * <p>与产品批次分不同的资源路径：两者共用 Lot 表与履历基础设施，但数量账完全独立。</p>
 */
@RestController
@RequestMapping("/api/v1/mes/npw-lots")
@RequiredArgsConstructor
public class NpwLotController {

    private final NpwLotService service;
    private final NpwSourceLotRepository sourceRepository;

    @GetMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.NPW_LOT_VIEW + "')")
    public Result<List<Lot>> list() {
        return Result.ok(service.list());
    }

    @GetMapping("/sources")
    @PreAuthorize("hasAuthority('" + MesPermissions.NPW_LOT_VIEW + "')")
    public Result<List<NpwSourceLot>> sources() {
        return Result.ok(sourceRepository.findByDeletedFalseOrderByCreateTimeDesc());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.NPW_LOT_CREATE + "')")
    public Result<Lot> create(@Valid @RequestBody CreateNpwLotRequest req) {
        return Result.ok(service.create(new NpwLotCommand(
                req.sourceLotNo(), req.qty(), req.npwType(), req.triggerType(),
                req.requester(), req.purpose(), req.equipmentId(), req.chamberId(),
                req.recipeId(), req.recipeVersion(), req.carrierId(), req.slotCount(),
                req.remark(), null)));
    }

    @PostMapping("/{lotNo}/release")
    @PreAuthorize("hasAuthority('" + MesPermissions.NPW_LOT_RELEASE + "')")
    public Result<Lot> release(@PathVariable String lotNo) {
        return Result.ok(service.release(lotNo));
    }

    /** 作废留痕：状态置 CANCELLED，数量同事务归还片源，履历只追加。 */
    @PostMapping("/{lotNo}/cancel")
    @PreAuthorize("hasAuthority('" + MesPermissions.NPW_LOT_CANCEL + "')")
    public Result<Lot> cancel(@PathVariable String lotNo, @RequestBody(required = false) CancelRequest req) {
        return Result.ok(service.cancel(lotNo, req == null ? null : req.reason()));
    }

    @GetMapping("/{lotNo}/events")
    @PreAuthorize("hasAuthority('" + MesPermissions.NPW_LOT_VIEW + "')")
    public Result<List<LotEvent>> events(@PathVariable String lotNo) {
        return Result.ok(service.listEvents(lotNo));
    }

    /** 取消原因码（引用字典，禁止自由文本驱动状态）。 */
    public record CancelRequest(String reason) {
    }
}
