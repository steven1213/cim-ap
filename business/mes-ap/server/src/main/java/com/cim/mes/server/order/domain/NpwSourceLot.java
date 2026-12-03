package com.cim.mes.server.order.domain;

import java.math.BigDecimal;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * NPW 片源批次——轻量库存账，承载「建批扣减 / 取消归还」的数量守恒。
 *
 * <p>对应行业 monitor source lot / WaitInuseBank：源片本身是可反复使用的资产，
 * 本轮只做库存占用，不做复用次数阈值与再生循环（后续范围）。
 * 批次号创建后不可改；不持有产品订单或工单。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_npw_source_lot", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_npw_source_no", columnNames = {"source_lot_no", "deleted"})
})
public class NpwSourceLot extends BaseDefData {

    @Column(name = "source_lot_no", length = 64, nullable = false)
    private String sourceLotNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "npw_type", length = 32, nullable = false)
    private NpwType npwType;

    /** 膜种 / 等级（行业按膜种与优先顺位选片）。 */
    @Column(name = "wafer_grade", length = 32)
    private String waferGrade;

    @Column(name = "qty_total", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyTotal;

    /** 可被建批占用的可用片数，单点写锁守门。 */
    @Column(name = "qty_available", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyAvailable;

    @Column(name = "uom", length = 16, nullable = false)
    private String uom;

    /** 仓库阶段：WAIT_INUSE / AFTER_INUSE / AFTER_RECYCLE。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "bank", length = 32, nullable = false)
    private NpwSourceBank bank;

    @Column(name = "carrier_id", length = 64)
    private String carrierId;

    @Column(name = "slot_count")
    private Integer slotCount;

    /** AVAILABLE / EXHAUSTED / HOLD。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private NpwSourceStatus status;

    @Column(name = "remark", length = 512)
    private String remark;
}
