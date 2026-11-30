package com.cim.mds.server.wiprule;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * 派工优先级等级（Lot Priority）——开批等级与派工排序口径源（V40，GAP-01）。
 *
 * <p>行业口径：Hot/急单/量产/试样/返工等等级是 MES/RTD 派工引擎的第一排序键，
 * 等级定义必须配置化而非引擎硬编码。{@code score} 越大越优先；{@code is_default}
 * 全局唯一（应用层守门）= 开批缺省等级；自动升级链
 * {@code escalate_after_hours + escalate_to_code}（目标必须存在且分值更高，应用层校验），
 * 升级执行归 MES 定时器，MDS 只存规则。</p>
 *
 * <p>priority_code 全局唯一、建后不可改（MES 开批/派工按字符串引用）。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_lot_priority", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_lot_priority", columnNames = {"priority_code", "deleted"})
})
public class CimLotPriority extends EditLockDefData {

    /** 等级编码（全局唯一，例：HOT / RUSH / NORMAL / TRIAL / REWORK）。 */
    @Column(name = "priority_code", length = 32, nullable = false)
    private String priorityCode;

    /** 等级名称（例：急单）。 */
    @Column(name = "priority_name", length = 128, nullable = false)
    private String priorityName;

    /** 派工分值（越大越优先；MES/RTD 排序口径源）。 */
    @Column(name = "score", nullable = false)
    private Integer score = Integer.valueOf(100);

    /** 是否开批缺省等级（全局唯一，应用层守门）。 */
    @Column(name = "is_default", nullable = false)
    private Boolean defaultFlag = Boolean.FALSE;

    /** 自动升级阈值（Lot 停留超 N 小时升级；空 = 不自动升级）。 */
    @Column(name = "escalate_after_hours")
    private BigDecimal escalateAfterHours;

    /** 升级目标等级编码（必须存在且分值更高；与 escalate_after_hours 成对配置）。 */
    @Column(name = "escalate_to_code", length = 32)
    private String escalateToCode;

    /** 是否启用（停用等级不再出现在开批/派工下拉）。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
