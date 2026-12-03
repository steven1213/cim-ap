package com.cim.mes.server.execution;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Flow 图节点投影仓储。 */
public interface MesFlowStepRepository extends JpaRepository<MesFlowStep, String> {

    /** 某版本整图（按步序升序）——Lot 执行按 (flow_code, flow_version) 精确取图。 */
    List<MesFlowStep> findByFlowCodeAndFlowVersionAndDeletedFalseOrderByStepNoAsc(
            String flowCode, Long flowVersion);

    Optional<MesFlowStep> findByFlowCodeAndFlowVersionAndStepIdAndDeletedFalse(
            String flowCode, Long flowVersion, String stepId);

    boolean existsByFlowCodeAndFlowVersionAndDeletedFalse(String flowCode, Long flowVersion);

    /** 该路线最新图版本（工单建单时版本锚点对齐用；同 flowCode 唯一 ACTIVE 版本）。 */
    java.util.Optional<MesFlowStep> findTopByFlowCodeAndDeletedFalseOrderByFlowVersionDesc(String flowCode);

    /** 投影整图替换式落库前的清旧（含软删残留；调用方须 flush）。 */
    void deleteByFlowCodeAndFlowVersion(String flowCode, Long flowVersion);
}
