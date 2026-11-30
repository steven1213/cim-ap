package com.cim.mds.server.wiprule;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * Hold 类型 + 放行条件矩阵——WIP 挂起治理的规则源（V40，GAP-05）。
 *
 * <p>行业口径（SiView 系）：Hold 不是单一动作而是类型族——人工/自动/未来/工程/质量/
 * 客诉/借出各有不同的放行流程。本表回答三件事：①这是哪类 Hold（type_key 七类固定枚举）；
 * ②能挂在什么对象上（scope 四级 LOT/WAFER/CARRIER/EQUIP，逗号分隔多选）；
 * ③放行需要什么（release_roles 角色集，空=任一授权者；requires_mrb 是否走 MRB；
 * requires_ocap_closed 是否需 OCAP 关闭）。Hold 原因码直接挂 reason_code 的
 * HOLD 类型子树（V16 已备），Hold 执行/流转/UnHold 动作归 MES。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_hold_type", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_hold_type", columnNames = {"type_key", "deleted"})
})
public class CimHoldType extends EditLockDefData {

    /** 类型语义键（固定七类：MAN/AUTO/FUTURE/ENG/QUAL/CUST/LOAN；建后不可改，MES 按键引用）。 */
    @Column(name = "type_key", length = 32, nullable = false)
    private String typeKey;

    /** 类型名称（例：工程 Hold）。 */
    @Column(name = "type_name", length = 128, nullable = false)
    private String typeName;

    /** 作用范围（逗号分隔四级：LOT/WAFER/CARRIER/EQUIP，应用层校验枚举）。 */
    @Column(name = "scope", length = 64, nullable = false)
    private String scope;

    /** 放行角色集（逗号分隔角色 code；空 = 任一持有放行权限者）。 */
    @Column(name = "release_roles", length = 512)
    private String releaseRoles;

    /** 放行是否需 MRB 判定（质量/客诉类常见）。 */
    @Column(name = "requires_mrb", nullable = false)
    private Boolean requiresMrb = Boolean.FALSE;

    /** 放行是否需 OCAP 关闭（8D/异常处置闭环）。 */
    @Column(name = "requires_ocap_closed", nullable = false)
    private Boolean requiresOcapClosed = Boolean.FALSE;

    /** 排序号（下拉/列表展示顺序）。 */
    @Column(name = "sort_no", nullable = false)
    private Integer sortNo = Integer.valueOf(100);

    /** 是否启用。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
