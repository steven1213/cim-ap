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
 * 合批对齐规则 API（V40，GAP-03）。
 *
 * <p>路径 {@code /api/v1/mds/batch-rules}；编辑锁复用
 * {@code /locations/{type}/{id}/lock}（type=batchRule）。</p>
 */
@RestController
@RequestMapping("/api/v1/mds")
@RequiredArgsConstructor
public class BatchRuleController {

    private final BatchRuleAdminService service;

    @PreAuthorize("hasAuthority('" + MdsPermissions.BATCH_RULE_VIEW + "')")
    @GetMapping("/batch-rules")
    public Result<List<BatchRuleAdminService.BatchRuleView>> list(
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.list(productId, keyword));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.BATCH_RULE_CREATE + "')")
    @PostMapping("/batch-rules")
    public Result<BatchRuleAdminService.BatchRuleView> create(
            @RequestBody BatchRuleAdminService.BatchRuleReq req) {
        return Result.ok(service.create(req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.BATCH_RULE_UPDATE + "')")
    @PutMapping("/batch-rules/{id}")
    public Result<BatchRuleAdminService.BatchRuleView> update(
            @PathVariable String id, @RequestBody BatchRuleAdminService.BatchRuleReq req) {
        return Result.ok(service.update(id, req));
    }

    @PreAuthorize("hasAuthority('" + MdsPermissions.BATCH_RULE_DELETE + "')")
    @DeleteMapping("/batch-rules/{id}")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok(null);
    }
}
