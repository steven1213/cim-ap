package com.cim.mds.server.reticle;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 光罩域跨域查询门面——其它业务域（flow 等）依赖光罩数据的唯一入口
 * （R2 边收敛，见 docs/business/mds-ap/server/arch-review-2026-11-30.md）。
 *
 * <p>规则：跨域<b>禁止</b>直接 import {@code CimReticle} 等实体/仓储
 * （{@code MdsPackageBoundaryTest} 棘轮守门）。反向引用检查（reticle 是否被流程层
 * 引用）走 {@link ReticleReferenceChecker} 防腐接口。</p>
 */
@Service
@RequiredArgsConstructor
public class ReticleAccess {

    private final CimReticleRepository reticleRepository;

    /** 光罩码存在（未删；流程节点 reticleRef / 工序 reticleCode 引用守门口径）。 */
    @Transactional(readOnly = true)
    public boolean reticleCodeExists(String reticleCode) {
        return reticleRepository.findByReticleCodeAndDeletedFalse(reticleCode).isPresent();
    }
}
