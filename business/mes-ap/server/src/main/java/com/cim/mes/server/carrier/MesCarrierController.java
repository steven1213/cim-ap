package com.cim.mes.server.carrier;

import java.util.List;

import com.cim.mes.server.console.MesPermissions;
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

/**
 * 载具实例 API——批量创建 / 绑定解绑 / 清洗闭环 / 停用恢复 / 报废 / 履历
 * （载具管理设计 v2 §7）。
 *
 * <p>路径 {@code /api/v1/mes/carriers}；查看类走 {@code mes:carrier:view}，
 * 生命周期动作统一走 {@code mes:carrier:manage}（release 人工恢复同权限口径，
 * 由动作语义+履历审计约束而非拆分权限码）。</p>
 */
@RestController
@RequestMapping("/api/v1/mes/carriers")
@RequiredArgsConstructor
public class MesCarrierController {

    private final MesCarrierService service;

    @GetMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_VIEW + "')")
    public Result<List<MesCarrierService.CarrierView>> list(
            @RequestParam(required = false) String specCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(specCode, status, keyword));
    }

    @PostMapping("/batch")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<List<MesCarrierService.CarrierView>> batchCreate(
            @Valid @RequestBody MesCarrierService.BatchCreateReq req) {
        return Result.ok(service.batchCreate(req));
    }

    @GetMapping("/{carrierNo}")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_VIEW + "')")
    public Result<MesCarrierService.CarrierView> detail(@PathVariable String carrierNo) {
        return Result.ok(service.detail(carrierNo));
    }

    @PostMapping("/{carrierNo}/bind")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<MesCarrierService.BindResult> bind(
            @PathVariable String carrierNo, @RequestBody MesCarrierService.BindReq req) {
        return Result.ok(service.bind(carrierNo, req));
    }

    @PostMapping("/{carrierNo}/unbind")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<MesCarrierService.CarrierView> unbind(@PathVariable String carrierNo) {
        return Result.ok(service.unbind(carrierNo));
    }

    @PostMapping("/{carrierNo}/clean-start")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<MesCarrierService.CarrierView> cleanStart(@PathVariable String carrierNo) {
        return Result.ok(service.cleanStart(carrierNo));
    }

    @PostMapping("/{carrierNo}/clean-done")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<MesCarrierService.CarrierView> cleanDone(@PathVariable String carrierNo) {
        return Result.ok(service.cleanDone(carrierNo));
    }

    @PostMapping("/{carrierNo}/hold")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<MesCarrierService.CarrierView> hold(
            @PathVariable String carrierNo, @RequestBody(required = false) MesCarrierService.ReasonReq req) {
        return Result.ok(service.hold(carrierNo, req));
    }

    @PostMapping("/{carrierNo}/release")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<MesCarrierService.CarrierView> release(@PathVariable String carrierNo) {
        return Result.ok(service.release(carrierNo));
    }

    @PostMapping("/{carrierNo}/scrap")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_MANAGE + "')")
    public Result<MesCarrierService.CarrierView> scrap(
            @PathVariable String carrierNo, @RequestBody MesCarrierService.ReasonReq req) {
        return Result.ok(service.scrap(carrierNo, req));
    }

    @GetMapping("/{carrierNo}/events")
    @PreAuthorize("hasAuthority('" + MesPermissions.CARRIER_VIEW + "')")
    public Result<List<MesCarrierEvent>> events(@PathVariable String carrierNo) {
        return Result.ok(service.events(carrierNo));
    }
}
