package com.cim.mes.server.execution;

import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 设备状态履历行（V9，设备执行域设计 §2.2）——append-only，只插入不更新。
 *
 * <p>source 区分写入来源：{@code INIT}（种子/首次可见）、{@code PROJECTION}
 * （MDS 人工改状态下发覆盖）、{@code TRACK_IN}（上机自动 SBY→PRD）、
 * {@code TRACK_OUT}（下机自动 PRD→SBY）。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_equipment_state_hist")
public class MesEquipmentStateHist extends BaseDefData {

    @Column(name = "equipment_code", length = 64, nullable = false)
    private String equipmentCode;

    @Column(name = "from_state", length = 16, nullable = false)
    private String fromState;

    @Column(name = "to_state", length = 16, nullable = false)
    private String toState;

    @Column(name = "reason_code", length = 64)
    private String reasonCode;

    @Column(name = "remark", length = 255)
    private String remark;

    /** 写入来源（INIT/PROJECTION/TRACK_IN/TRACK_OUT）。 */
    @Column(name = "source", length = 16, nullable = false)
    private String source;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;
}
