package com.cim.mes.server.execution;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** Flow 图边投影仓储（P1 只收不消费）。 */
public interface MesFlowEdgeRepository extends JpaRepository<MesFlowEdge, String> {

    List<MesFlowEdge> findByFlowCodeAndFlowVersionAndDeletedFalse(String flowCode, Long flowVersion);

    /** 投影整图替换式落库前的清旧（同事务，调用方须 flush）。 */
    void deleteByFlowCodeAndFlowVersion(String flowCode, Long flowVersion);
}
