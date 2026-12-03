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
 * 设备投影行——MDS 设备主数据在 MES 的<b>执行视图</b>（V9，设备执行域设计 §2.2）。
 *
 * <p>主数据归 MDS（cim_equipment）；本表经独立主题 {@code mds.equipment.changed}
 * 单向投影。{@code stateCode} 是<b>执行态真相源</b>：初始值来自 MDS 下发，此后随
 * MES 执行事务自动演进（TrackIn SBY→PRD / TrackOut PRD→SBY）；MDS 人工改状态
 * 事件以 PROJECTION source 覆盖（主数据级人工修正优先）。幂等键
 * {@code (EQUIPMENT, equipment_code)} + mds_version 单调门防乱序回退。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_equipment", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_equipment_code", columnNames = {"equipment_code", "deleted"})
})
public class MesEquipment extends BaseDefData {

    /** 设备编码（幂等键；MDS 全局唯一主标识）。 */
    @Column(name = "equipment_code", length = 64, nullable = false)
    private String equipmentCode;

    @Column(name = "equipment_name", length = 128, nullable = false)
    private String equipmentName;

    /** 设备细类（classCode，透传展示）。 */
    @Column(name = "class_code", length = 32)
    private String classCode;

    /** 可载晶径 CSV（透传）。 */
    @Column(name = "wafer_sizes", length = 64)
    private String waferSizes;

    @Column(name = "batch_min")
    private Integer batchMin;

    @Column(name = "batch_max")
    private Integer batchMax;

    /** 当前状态（E10 口径；执行态真相源——初始为投影值，随执行事务演进）。 */
    @Column(name = "state_code", length = 16, nullable = false)
    private String stateCode;

    /** 投影生命周期态（ACTIVE/DISABLED；DISABLED=主数据已删/停用，TrackIn 拦截）。 */
    @Column(name = "state", length = 16, nullable = false)
    private String state;

    /** MDS 侧版本（单调门：仅接受 > 当前值的变更，防乱序回退）。 */
    @Column(name = "mds_version", nullable = false)
    private Long mdsVersion;

    @Column(name = "synced_at", nullable = false)
    private LocalDateTime syncedAt;
}
