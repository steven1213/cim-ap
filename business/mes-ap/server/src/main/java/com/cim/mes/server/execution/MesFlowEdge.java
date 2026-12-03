package com.cim.mes.server.execution;

import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * Flow 图边投影行（V8，路线执行设计 §2.1）——P1 只收不消费，为 P2 分支/返工免改契约。
 */
@Getter
@Setter
@Entity
@Table(name = "mes_flow_edge", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_flow_edge",
                columnNames = {"flow_code", "flow_version", "from_step_id", "to_step_id", "edge_type", "deleted"})
})
public class MesFlowEdge extends BaseDefData {

    @Column(name = "flow_code", length = 64, nullable = false)
    private String flowCode;

    @Column(name = "flow_version", nullable = false)
    private Long flowVersion;

    @Column(name = "from_step_id", length = 64, nullable = false)
    private String fromStepId;

    @Column(name = "to_step_id", length = 64, nullable = false)
    private String toStepId;

    /** 边语义 MAIN/PASS/FAIL/REWORK。 */
    @Column(name = "edge_type", length = 16, nullable = false)
    private String edgeType;

    /** 条件表达式（P2 分支裁决用）。 */
    @Column(name = "condition_expr", length = 255)
    private String conditionExpr;

    @Column(name = "synced_at")
    private LocalDateTime syncedAt;
}
