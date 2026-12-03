package com.cim.mes.server.order.interfaces.erp;

import java.util.List;

import com.cim.mes.server.console.MesPermissions;
import com.cim.spring.support.web.Result;

import jakarta.validation.Valid;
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

/** ERP 编码映射维护 API（前端页面在 P2，本阶段先把字典管理能力做出来）。 */
@RestController
@RequestMapping("/api/v1/mes/erp-mappings")
@RequiredArgsConstructor
public class ErpCodeMappingController {

    private final ErpCodeMappingService service;

    @GetMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.ERP_MAPPING_MANAGE + "')")
    public Result<List<ErpCodeMapping>> list(@RequestParam(required = false) String externalSystem) {
        return Result.ok(service.list(externalSystem));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.ERP_MAPPING_MANAGE + "')")
    public Result<ErpCodeMapping> create(@Valid @RequestBody ErpCodeMappingService.MappingInput req) {
        return Result.ok(service.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + MesPermissions.ERP_MAPPING_MANAGE + "')")
    public Result<ErpCodeMapping> update(@PathVariable String id,
                                         @Valid @RequestBody ErpCodeMappingService.MappingInput req) {
        return Result.ok(service.update(id, req));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + MesPermissions.ERP_MAPPING_MANAGE + "')")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
