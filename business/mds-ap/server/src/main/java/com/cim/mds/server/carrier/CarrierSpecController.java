package com.cim.mds.server.carrier;

import java.util.List;

import com.cim.mds.server.security.MdsPermissions;
import com.cim.spring.support.web.Result;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 载具规格（Carrier Spec）API——规格层主数据（V45 域重写）。
 *
 * <p>路径 {@code /api/v1/mds/carrier-specs}；编辑锁复用
 * {@code /locations/{type}/{id}/lock}（type=carrier_spec）。</p>
 */
@RestController
@RequestMapping("/api/v1/mds")
@RequiredArgsConstructor
public class CarrierSpecController {

    private final CarrierSpecAdminService service;

    @PreAuthorize("hasAuthority('" + MdsPermissions.CARRIER_SPEC_VIEW + "')")
    @GetMapping("/carrier-specs")
    public Result<List<CarrierSpecAdminService.CarrierSpecView>> specs(
            @RequestParam(required = false) String carrierType,
            @RequestParam(required = false) String waferSize,
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(carrierType, waferSize, keyword));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.CARRIER_SPEC_CREATE + "')")
    @PostMapping("/carrier-specs")
    public Result<CarrierSpecAdminService.CarrierSpecView> create(
            @RequestBody CarrierSpecAdminService.CarrierSpecReq req) {
        return Result.ok(service.create(req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.CARRIER_SPEC_UPDATE + "')")
    @PutMapping("/carrier-specs/{id}")
    public Result<CarrierSpecAdminService.CarrierSpecView> update(
            @PathVariable String id, @RequestBody CarrierSpecAdminService.CarrierSpecReq req) {
        return Result.ok(service.update(id, req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.CARRIER_SPEC_DELETE + "')")
    @DeleteMapping("/carrier-specs/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok(null);
    }
}
