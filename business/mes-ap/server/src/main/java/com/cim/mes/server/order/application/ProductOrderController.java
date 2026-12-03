package com.cim.mes.server.order.application;

import java.util.List;

import com.cim.mes.server.console.MesPermissions;
import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrder;
import com.cim.mes.server.order.domain.ProductOrderCommand;
import com.cim.mes.server.order.domain.ProductOrderService;
import com.cim.spring.support.web.Result;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 生产订单本地 API。
 *
 * <p>只服务 MES 本地创建；ERP 下发走 {@code interfaces/erp} 的集成事件入口。
 * 两条路径共用 {@link ProductOrderService}，不存在第二套创建逻辑。</p>
 */
@RestController
@RequestMapping("/api/v1/mes/product-orders")
@RequiredArgsConstructor
public class ProductOrderController {

    private final ProductOrderService service;

    @GetMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.PRODUCT_ORDER_VIEW + "')")
    public Result<List<ProductOrder>> list() {
        return Result.ok(service.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.PRODUCT_ORDER_CREATE + "')")
    public Result<ProductOrder> create(@Valid @RequestBody CreateProductOrderRequest req) {
        ProductOrderCommand cmd = new ProductOrderCommand(
                OrderSource.LOCAL, null, null, null, null,
                req.orderName(), req.productCode(), req.productVersion(), req.productDescription(),
                req.qtyOrdered(), req.uom(), req.priority(), req.dueAt(),
                req.plannedStartAt(), req.plannedEndAt(),
                ProductOrderCommand.ACTION_UPSERT, null);
        return Result.ok(service.createLocal(cmd));
    }

    /** 本地草稿编辑（仅 LOCAL + DRAFT；ERP 下发与已确认订单由领域服务拒绝 2004）。 */
    @PutMapping("/{orderNo}")
    @PreAuthorize("hasAuthority('" + MesPermissions.PRODUCT_ORDER_UPDATE + "')")
    public Result<ProductOrder> update(@PathVariable String orderNo,
                                       @Valid @RequestBody CreateProductOrderRequest req) {
        ProductOrderCommand cmd = new ProductOrderCommand(
                OrderSource.LOCAL, null, null, null, null,
                req.orderName(), req.productCode(), req.productVersion(), req.productDescription(),
                req.qtyOrdered(), req.uom(), req.priority(), req.dueAt(),
                req.plannedStartAt(), req.plannedEndAt(),
                ProductOrderCommand.ACTION_UPSERT, null);
        return Result.ok(service.updateLocal(orderNo, cmd));
    }

    @PostMapping("/{orderNo}/confirm")
    @PreAuthorize("hasAuthority('" + MesPermissions.PRODUCT_ORDER_CONFIRM + "')")
    public Result<ProductOrder> confirm(@PathVariable String orderNo) {
        return Result.ok(service.confirm(orderNo));
    }

    @PostMapping("/{orderNo}/cancel")
    @PreAuthorize("hasAuthority('" + MesPermissions.PRODUCT_ORDER_CANCEL + "')")
    public Result<ProductOrder> cancel(@PathVariable String orderNo, @RequestBody(required = false) CancelRequest req) {
        return Result.ok(service.cancel(orderNo, req == null ? null : req.reason()));
    }

    /** 取消原因（可选，自由文本只做审计，不驱动状态）。 */
    public record CancelRequest(String reason) {
    }
}
