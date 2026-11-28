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
 * 抽检计划 API（V41，GAP-08）。
 *
 * <p>路径 {@code /api/v1/mds/sampling-plans}；编辑锁复用
 * {@code /locations/{type}/{id}/lock}（type=samplingPlan）。</p>
 */
@RestController
@RequestMapping("/api/v1/mds")
@RequiredArgsConstructor
public class SamplingPlanController {

    private final SamplingPlanAdminService service;

    @PreAuthorize("hasAuthority('" + MdsPermissions.SAMPLING_VIEW + "')")
    @GetMapping("/sampling-plans")
    public Result<List<SamplingPlanAdminService.SamplingPlanView>> list(
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(keyword));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.SAMPLING_CREATE + "')")
    @PostMapping("/sampling-plans")
    public Result<SamplingPlanAdminService.SamplingPlanView> create(
            @RequestBody SamplingPlanAdminService.SamplingPlanReq req) {
        return Result.ok(service.create(req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.SAMPLING_UPDATE + "')")
    @PutMapping("/sampling-plans/{id}")
    public Result<SamplingPlanAdminService.SamplingPlanView> update(
            @PathVariable String id, @RequestBody SamplingPlanAdminService.SamplingPlanReq req) {
        return Result.ok(service.update(id, req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.SAMPLING_DELETE + "')")
    @DeleteMapping("/sampling-plans/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok(null);
    }
}
