package com.cim.mds.server.wafemap;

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
 * Wafer Map 模板 API（V44 收官轮）。
 *
 * <p>路径 {@code /api/v1/mds/wafer-map-templates}；编辑锁复用
 * {@code /locations/{type}/{id}/lock}（type=waferMap）。</p>
 */
@RestController
@RequestMapping("/api/v1/mds")
@RequiredArgsConstructor
public class WaferMapController {

    private final WaferMapAdminService service;

    @PreAuthorize("hasAuthority('" + MdsPermissions.WMAP_VIEW + "')")
    @GetMapping("/wafer-map-templates")
    public Result<List<WaferMapAdminService.WaferMapView>> list(
            @RequestParam(required = false) String waferSize,
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(waferSize, keyword));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.WMAP_CREATE + "')")
    @PostMapping("/wafer-map-templates")
    public Result<WaferMapAdminService.WaferMapView> create(
            @RequestBody WaferMapAdminService.WaferMapReq req) {
        return Result.ok(service.create(req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.WMAP_UPDATE + "')")
    @PutMapping("/wafer-map-templates/{id}")
    public Result<WaferMapAdminService.WaferMapView> update(
            @PathVariable String id, @RequestBody WaferMapAdminService.WaferMapReq req) {
        return Result.ok(service.update(id, req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.WMAP_DELETE + "')")
    @DeleteMapping("/wafer-map-templates/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok(null);
    }
}
