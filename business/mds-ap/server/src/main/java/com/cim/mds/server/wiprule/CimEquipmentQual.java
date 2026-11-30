package com.cim.mds.server.wiprule;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * 设备资格矩阵（Equipment Qualification）——机台的时效性运行许可（V41）。
 *
 * <p>与 capability 的并存口径（评审拍板）：capability=静态能跑（{capabilityCode,
 * waferSize}，V7/V35），qual=时效性许可。维度 equipment_id × recipe_ref? × product_id?
 * （两者皆空=设备级通用资格）；qual_state QUALIFIED（有效）/EXPIRED（过期）/
 * SUSPENDED（人工暂停）；生效期 from/to；过期动作 expire_action LOCK（锁机）/
 * WARN（仅提示）。</p>
 *
 * <p>过期判定不落库：运行时 GET /equipment-quals/check 按 now() 实时计算，
 * MES 开批/派工前调用，EXPIRED 即按 expire_action 处置——避免定时器改库引入的
 * 状态漂移，历史生效期记录始终可追溯。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_equipment_qual", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_eqp_qual",
                columnNames = {"equipment_id", "recipe_ref", "product_id", "deleted"})
})
public class CimEquipmentQual extends EditLockDefData {

    /** 限定状态：有效。 */
    public static final String STATE_QUALIFIED = "QUALIFIED";
    /** 限定状态：过期（生效期已尽，按 expire_action 处置）。 */
    public static final String STATE_EXPIRED = "EXPIRED";
    /** 限定状态：人工暂停（质量/工程冻结，与过期无关）。 */
    public static final String STATE_SUSPENDED = "SUSPENDED";

    /** 过期动作：锁机（MES 禁止 TRACK IN / 派工）。 */
    public static final String ACTION_LOCK = "LOCK";
    /** 过期动作：仅提示（放行但告警）。 */
    public static final String ACTION_WARN = "WARN";

    /** 设备（cim_equipment 主键）。 */
    @Column(name = "equipment_id", length = 64, nullable = false)
    private String equipmentId;

    /** 配方引用（RMS PPID 口径；空 = 不限定配方）。 */
    @Column(name = "recipe_ref", length = 128)
    private String recipeRef;

    /** 产品（cim_product 主键；空 = 不限定产品）。 */
    @Column(name = "product_id", length = 64)
    private String productId;

    /** 限定状态（QUALIFIED/EXPIRED/SUSPENDED；EXPIRED 亦可由运行时按 now() 推导）。 */
    @Column(name = "qual_state", length = 16, nullable = false)
    private String qualState = STATE_QUALIFIED;

    /** 生效起（含）。 */
    @Column(name = "effective_from", nullable = false)
    private LocalDateTime effectiveFrom;

    /** 生效止（含）。 */
    @Column(name = "effective_to", nullable = false)
    private LocalDateTime effectiveTo;

    /** 过期动作（LOCK=锁机 / WARN=仅提示）。 */
    @Column(name = "expire_action", length = 16, nullable = false)
    private String expireAction = ACTION_LOCK;

    /** 是否启用。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
