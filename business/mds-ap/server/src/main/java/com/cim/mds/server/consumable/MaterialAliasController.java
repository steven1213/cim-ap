package com.cim.mds.server.consumable;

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
 * 物料别名 API（V42 评审 P2）。
 *
 * <p>路径 {@code /api/v1/mds/material-aliases}；编辑锁复用
 * {@code /locations/{type}/{id}/lock}（type=materialAlias）。</p>
 */
@RestController
@RequestMapping("/api/v1/mds")
@RequiredArgsConstructor
public class MaterialAliasController {

    private final MaterialAliasAdminService service;

    @PreAuthorize("hasAuthority('" + MdsPermissions.MALIAS_VIEW + "')")
    @GetMapping("/material-aliases")
    public Result<List<MaterialAliasAdminService.MaterialAliasView>> list(
            @RequestParam(required = false) String consumableId,
            @RequestParam(required = false) String aliasType,
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(consumableId, aliasType, keyword));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.MALIAS_CREATE + "')")
    @PostMapping("/material-aliases")
    public Result<MaterialAliasAdminService.MaterialAliasView> create(
            @RequestBody MaterialAliasAdminService.MaterialAliasReq req) {
        return Result.ok(service.create(req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.MALIAS_UPDATE + "')")
    @PutMapping("/material-aliases/{id}")
    public Result<MaterialAliasAdminService.MaterialAliasView> update(
            @PathVariable String id, @RequestBody MaterialAliasAdminService.MaterialAliasReq req) {
        return Result.ok(service.update(id, req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.MALIAS_DELETE + "')")
    @DeleteMapping("/material-aliases/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok(null);
    }
}
