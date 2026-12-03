package com.cim.mes.server.order.application;

import java.math.BigDecimal;
import java.util.List;

import com.cim.mes.server.console.MesPermissions;
import com.cim.mes.server.order.domain.WorkOrder;
import com.cim.mes.server.order.domain.WorkOrderService;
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

/** 工单 API（P0：人工建单 / 发工 / 完工 / 撤销回退数量）。 */
@RestController
@RequestMapping("/api/v1/mes/work-orders")
@RequiredArgsConstructor
public class WorkOrderController {

    private final WorkOrderService service;

    @GetMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.WORK_ORDER_VIEW + "')")
    public Result<List<WorkOrder>> list(@RequestParam(required = false) String orderNo) {
        return Result.ok(orderNo == null || orderNo.isBlank()
                ? service.list() : service.listByOrder(orderNo));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.WORK_ORDER_CREATE + "')")
    public Result<WorkOrder> create(@Valid @RequestBody CreateWorkOrderRequest req) {
        return Result.ok(service.create(req.orderNo(), req.flowCode(), req.qtyPlanned(),
                req.siteCode(), req.areaCode(), req.bayCode(), req.stageCode(),
                req.scheduledStart(), req.scheduledEnd()));
    }

    @PostMapping("/{workOrderNo}/release")
    @PreAuthorize("hasAuthority('" + MesPermissions.WORK_ORDER_RELEASE + "')")
    public Result<WorkOrder> release(@PathVariable String workOrderNo) {
        return Result.ok(service.release(workOrderNo));
    }

    @PostMapping("/{workOrderNo}/complete")
    @PreAuthorize("hasAuthority('" + MesPermissions.WORK_ORDER_COMPLETE + "')")
    public Result<WorkOrder> complete(@PathVariable String workOrderNo,
                                      @RequestBody(required = false) CompleteRequest req) {
        BigDecimal done = req == null ? null : req.qtyCompleted();
        BigDecimal scrap = req == null ? null : req.qtyScrapped();
        return Result.ok(service.complete(workOrderNo, done, scrap));
    }

    /** 撤销工单：占用数量同事务退回生产订单。 */
    @PostMapping("/{workOrderNo}/cancel")
    @PreAuthorize("hasAuthority('" + MesPermissions.WORK_ORDER_CANCEL + "')")
    public Result<WorkOrder> cancel(@PathVariable String workOrderNo) {
        return Result.ok(service.cancel(workOrderNo));
    }

    /** 完工数量（缺省按计划全数合格）。 */
    public record CompleteRequest(BigDecimal qtyCompleted, BigDecimal qtyScrapped) {
    }
}
