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
 * Flow 图节点投影行——MDS 结构化路线在 MES 的执行视图（V8，路线执行设计 §2.1）。
 *
 * <p>经独立主题 {@code mds.flow.changed} 单向投影（MDS activate 发布全图 / disable 发布空图）。
 * <b>全版本永久保留</b>（不随 DISABLED 删除）——在制 Lot 按 (flow_code, flow_version)
 * 精确取自己版本的图，实现「旧批旧路线」，等效行业路线版本快照。
 * 幂等键 {@code (FLOW, flow_code, flow_version)} + mds_version 单调门。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_flow_step", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_flow_step",
                columnNames = {"flow_code", "flow_version", "step_id", "deleted"})
})
public class MesFlowStep extends BaseDefData {

    /** 路线编码（业务键之一）。 */
    @Column(name = "flow_code", length = 64, nullable = false)
    private String flowCode;

    /** 路线版本号（MDS versionNo，业务键之一；版本治理：生效版本不可原地改）。 */
    @Column(name = "flow_version", nullable = false)
    private Long flowVersion;

    /** MDS 节点 nodeId。 */
    @Column(name = "step_id", length = 64, nullable = false)
    private String stepId;

    /** 步序（推进顺序基准：取 step_no 大于当前的最小可执行步）。 */
    @Column(name = "step_no", nullable = false)
    private Integer stepNo;

    /** 节点类型 START/END/PROCESS/INSPECT/REWORK/DECISION/SUBFLOW/SPLIT/MERGE。 */
    @Column(name = "step_type", length = 16, nullable = false)
    private String stepType;

    @Column(name = "step_code", length = 64)
    private String stepCode;

    @Column(name = "step_name", length = 128)
    private String stepName;

    /** 工序编码（Lot.currentOperationCode 指针对齐字段）。 */
    @Column(name = "operation_code", length = 64)
    private String operationCode;

    /** 配方引用（TrackIn 缺省值，P1 提示性回显不强制）。 */
    @Column(name = "recipe_ref", length = 128)
    private String recipeRef;

    /** 设备类型约束（P1 只展示）。 */
    @Column(name = "equip_type", length = 64)
    private String equipType;

    /** 步末自动 Hold 点（TrackOut 同事务置 Lot→HOLD）。 */
    @Column(name = "hold_point", nullable = false)
    private Boolean holdPoint = Boolean.FALSE;

    /** Q-time 下限（P1 只投影不执行）。 */
    @Column(name = "qtime_min")
    private Integer qtimeMin;

    /** Q-time 上限（P1 只投影不执行）。 */
    @Column(name = "qtime_max")
    private Integer qtimeMax;

    /** 该版本投影时的路线状态（ACTIVE/DISABLED；DISABLED 不删行——旧批仍需读图）。 */
    @Column(name = "flow_state", length = 16)
    private String flowState;

    @Column(name = "synced_at")
    private LocalDateTime syncedAt;
}
