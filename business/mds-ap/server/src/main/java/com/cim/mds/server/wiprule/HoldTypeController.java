package com.cim.mds.server.wiprule;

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
 * Hold 类型 API（V40，GAP-05）。
 *
 * <p>路径 {@code /api/v1/mds/hold-types}；编辑锁复用
 * {@code /locations/{type}/{id}/lock}（type=holdType）。</p>
 */
@RestController
@RequestMapping("/api/v1/mds")
@RequiredArgsConstructor
public class HoldTypeController {

    private final HoldTypeAdminService service;

    @PreAuthorize("hasAuthority('" + MdsPermissions.HOLD_TYPE_VIEW + "')")
    @GetMapping("/hold-types")
    public Result<List<HoldTypeAdminService.HoldTypeView>> list(
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(keyword));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.HOLD_TYPE_CREATE + "')")
    @PostMapping("/hold-types")
    public Result<HoldTypeAdminService.HoldTypeView> create(
            @RequestBody HoldTypeAdminService.HoldTypeReq req) {
        return Result.ok(service.create(req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.HOLD_TYPE_UPDATE + "')")
    @PutMapping("/hold-types/{id}")
    public Result<HoldTypeAdminService.HoldTypeView> update(
            @PathVariable String id, @RequestBody HoldTypeAdminService.HoldTypeReq req) {
        return Result.ok(service.update(id, req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.HOLD_TYPE_DELETE + "')")
    @DeleteMapping("/hold-types/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok(null);
    }
}
