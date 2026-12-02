package com.cim.mes.server.projection;

import java.util.List;

import com.cim.spring.support.web.Result;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 执行态投影查询 API——派工热路径只读本库，不跨 AP。
 *
 * <p>需要完整建模数据（flow_xml / 配方 body / ECN 历史）时到 MDS 查询，
 * MES 不提供也不复制这些字段（mds-mes-integration-design D1）。</p>
 */
@RestController
@RequestMapping("/api/v1/mes")
@RequiredArgsConstructor
public class ProjectionController {

    private final MesMdProjectionRepository repository;

    @GetMapping("/projections")
    public Result<List<MesMdProjection>> lookup(
            @RequestParam String domain,
            @RequestParam(required = false) String siteCode,
            @RequestParam(required = false) String state) {
        return Result.ok(repository.lookup(domain, siteCode, state));
    }
}
