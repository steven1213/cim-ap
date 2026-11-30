package com.cim.mds.server.wiprule;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * 合批对齐规则（Batch Rule）——MES 拆合批判定口径源（V40，GAP-03）。
 *
 * <p>行业口径：合批（Merge/Batch）必须先定义「什么算可合」——同流程同节点
 * （SAME_NODE）还是同工序类型即可（SAME_STEP_TYPE）；数量守恒开关决定合并时
 * 是否强制片数守恒；尾批阈值（剩余片数 ≤ tailend_min_qty）决定尾批并入前批。
 * 口径不配置，执行层必然硬编码——这是评审 GAP-03 的落点。一个产品一条规则
 * （uk product_id）；数量守恒运算、拆合批执行事务归 MES。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_batch_rule", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_batch_rule_code", columnNames = {"rule_code", "deleted"}),
        @UniqueConstraint(name = "uk_cim_batch_rule_prod", columnNames = {"product_id", "deleted"})
})
public class CimBatchRule extends EditLockDefData {

    /** 规则编码（全局唯一，例：BR-P001）。 */
    @Column(name = "rule_code", length = 32, nullable = false)
    private String ruleCode;

    /** 产品主键（cim_product.id，一个产品一条规则）。 */
    @Column(name = "product_id", length = 64, nullable = false)
    private String productId;

    /** 对齐口径（SAME_NODE 同流程同节点 / SAME_STEP_TYPE 同工序类型）。 */
    @Column(name = "align_mode", length = 16, nullable = false)
    private String alignMode = "SAME_NODE";

    /** 合并时是否强制片数守恒（守恒 = 拆合只搬片不造片/毁片）。 */
    @Column(name = "keep_qty_balance", nullable = false)
    private Boolean keepQtyBalance = Boolean.TRUE;

    /** 尾批阈值（剩余片数 ≤ 阈值并入前批；空 = 不启用尾批规则）。 */
    @Column(name = "tailend_min_qty")
    private Integer tailendMinQty;

    /** 是否启用。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
