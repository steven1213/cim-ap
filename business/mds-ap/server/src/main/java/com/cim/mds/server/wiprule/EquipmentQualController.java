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
 * 设备资格矩阵 API（V41）。
 *
 * <p>路径 {@code /api/v1/mds/equipment-quals}；编辑锁复用
 * {@code /locations/{type}/{id}/lock}（type=equipQual）。运行时判定端点
 * {@code GET /equipment-quals/check}：now() 实时计算，MES 开批/派工前调用，
 * EXPIRED 按 expire_action 处置（LOCK=锁机）。</p>
 */
@RestController
@RequestMapping("/api/v1/mds")
@RequiredArgsConstructor
public class EquipmentQualController {

    private final EquipmentQualAdminService service;

    @PreAuthorize("hasAuthority('" + MdsPermissions.EQUAL_VIEW + "')")
    @GetMapping("/equipment-quals")
    public Result<List<EquipmentQualAdminService.EquipmentQualView>> list(
            @RequestParam(required = false) String equipmentId,
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(equipmentId, keyword));
    }

    /** 运行时资格判定（无写权限要求，持有 view 即可查——MES 侧集成口径）。 */
    @PreAuthorize("hasAuthority('" + MdsPermissions.EQUAL_VIEW + "')")
    @GetMapping("/equipment-quals/check")
    public Result<EquipmentQualAdminService.QualCheckView> check(
            @RequestParam String equipmentId,
            @RequestParam(required = false) String recipeRef,
            @RequestParam(required = false) String productId) {
        return Result.ok(service.check(equipmentId, recipeRef, productId));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.EQUAL_CREATE + "')")
    @PostMapping("/equipment-quals")
    public Result<EquipmentQualAdminService.EquipmentQualView> create(
            @RequestBody EquipmentQualAdminService.EquipmentQualReq req) {
        return Result.ok(service.create(req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.EQUAL_UPDATE + "')")
    @PutMapping("/equipment-quals/{id}")
    public Result<EquipmentQualAdminService.EquipmentQualView> update(
            @PathVariable String id, @RequestBody EquipmentQualAdminService.EquipmentQualReq req) {
        return Result.ok(service.update(id, req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.EQUAL_DELETE + "')")
    @DeleteMapping("/equipment-quals/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok(null);
    }
}
