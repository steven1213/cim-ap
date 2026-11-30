package com.cim.mds.server.flow;

import com.cim.mds.server.reticle.ReticleReferenceChecker;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * {@link ReticleReferenceChecker} 的 flow 侧实现——光罩删除守门的引用事实源。
 *
 * <p>工序（CimOperation.reticleRef）与流程步骤（CimFlowStep.reticleRef）任一
 * 启用行引用即视为被占用（与工序删除守门同口径，引用闭环）。</p>
 */
@Component
@RequiredArgsConstructor
public class FlowReticleReferenceChecker implements ReticleReferenceChecker {

    private final CimOperationRepository operationRepository;
    private final CimFlowStepRepository stepRepository;

    @Override
    public boolean isReferencedByFlow(String reticleCode) {
        return operationRepository.existsByReticleRefAndDeletedFalse(reticleCode)
                || stepRepository.existsByReticleRefAndDeletedFalse(reticleCode);
    }
}
