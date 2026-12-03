package com.cim.mes.server.order.application;

import java.util.List;

import com.cim.mes.server.console.MesPermissions;
import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotCommand;
import com.cim.mes.server.order.domain.LotEvent;
import com.cim.mes.server.order.domain.LotService;
import com.cim.spring.support.web.Result;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 批次 API（人工建批 / 发放 / 作废留痕 / 履历查询）。 */
@RestController
@RequestMapping("/api/v1/mes/lots")
@RequiredArgsConstructor
public class LotController {

    private final LotService service;

    @GetMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.LOT_VIEW + "')")
    public Result<List<Lot>> list(@RequestParam(required = false) String workOrderNo) {
        return Result.ok(workOrderNo == null || workOrderNo.isBlank()
                ? service.list() : service.listByWorkOrder(workOrderNo));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.LOT_CREATE + "')")
    public Result<Lot> create(@Valid @RequestBody CreateLotRequest req) {
        return Result.ok(service.create(new LotCommand(
                req.workOrderNo(), req.qty(), req.uom(), req.lotType(), req.carrierId(), req.slotCount(),
                req.scheduledStart(), req.scheduledEnd(), req.remark(), null)));
    }

    @PostMapping("/{lotNo}/release")
    @PreAuthorize("hasAuthority('" + MesPermissions.LOT_RELEASE + "')")
    public Result<Lot> release(@PathVariable String lotNo) {
        return Result.ok(service.release(lotNo));
    }

    /** 作废留痕：状态置 CANCELLED，数量同事务回退工单，履历只追加。 */
    @PostMapping("/{lotNo}/cancel")
    @PreAuthorize("hasAuthority('" + MesPermissions.LOT_CANCEL + "')")
    public Result<Lot> cancel(@PathVariable String lotNo, @RequestBody(required = false) CancelRequest req) {
        return Result.ok(service.cancel(lotNo, req == null ? null : req.reason()));
    }

    @GetMapping("/{lotNo}/events")
    @PreAuthorize("hasAuthority('" + MesPermissions.LOT_VIEW + "')")
    public Result<List<LotEvent>> events(@PathVariable String lotNo) {
        return Result.ok(service.listEvents(lotNo));
    }

    /** 取消原因码（引用字典，禁止自由文本驱动状态）。 */
    public record CancelRequest(String reason) {
    }
}
