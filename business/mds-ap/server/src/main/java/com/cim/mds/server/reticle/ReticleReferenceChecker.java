package com.cim.mds.server.reticle;

/**
 * 光罩引用守门（防腐接口）——reticle 域不直接 import flow 域的仓储。
 *
 * <p>删除守门需要回答「这个光罩是否被流程层（工序 reticleRef / 流程步骤 reticleRef）
 * 引用」，而引用事实在 flow 域。此前 reticle 直接 import
 * {@code CimOperationRepository}/{@code CimFlowStepRepository}，造成 reticle↔flow
 * 双向依赖；现在由 flow 侧提供实现（{@code FlowReticleReferenceChecker}），
 * Spring 注入，依赖单向 flow→reticle。</p>
 */
public interface ReticleReferenceChecker {

    /** 该光罩编码是否被流程层（工序/流程步骤）按 reticleRef 引用（软删行除外）。 */
    boolean isReferencedByFlow(String reticleCode);
}
