package com.cim.mes.server.carrier;

import java.time.LocalDateTime;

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
 * 载具实例——逐台载具生命周期<b>唯一权威</b>（V7，载具管理设计 v2 §3.4）。
 *
 * <p>一物一码：carrier_no = {@code {prefix}{spec_code}-{5位流水}}，MES 生成、
 * 全局唯一、全生命周期不变。规格（类型/槽数/阈值）实时读投影 mes_carrier_spec
 * （无快照列——MDS 调整阈值立即生效）；本表只持计数轴与绑定关系：</p>
 * <ul>
 *   <li>clean_count 累计清洗次数（寿命轴，清洗不复位）；</li>
 *   <li>use_count 本清洗周期绑定次数（清洗后复位）；</li>
 *   <li>usage_minutes 本清洗周期累计使用时长（绑定/解绑差值累加，清洗后复位）。</li>
 * </ul>
 * current_lot_no 与 mes_lot.carrier_id 同事务互指（绑定口径见设计 §6）。
 */
@Getter
@Setter
@Entity
@Table(name = "mes_carrier", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_carrier_no", columnNames = {"carrier_no", "deleted"})
})
public class MesCarrier extends BaseDefData {

    /** 实例号=全局唯一码（一物一码，建后不可改）。 */
    @Column(name = "carrier_no", length = 64, nullable = false)
    private String carrierNo;

    /** 规格码（引用 mes_carrier_spec 投影；校验与展示实时读投影）。 */
    @Column(name = "spec_code", length = 32, nullable = false)
    private String specCode;

    /** 状态机（见 {@link CarrierStatus}）。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private CarrierStatus status;

    /** 累计清洗次数（寿命轴）。 */
    @Column(name = "clean_count", nullable = false)
    private Integer cleanCount = 0;

    /** 本清洗周期绑定次数（清洗后复位）。 */
    @Column(name = "use_count", nullable = false)
    private Integer useCount = 0;

    /** 本清洗周期累计使用时长（分钟；绑定/解绑差值累加，清洗后复位）。 */
    @Column(name = "usage_minutes", nullable = false)
    private Integer usageMinutes = 0;

    /** 当前绑定批次（IN_USE 非空；与 mes_lot.carrier_id 同事务互指）。 */
    @Column(name = "current_lot_no", length = 64)
    private String currentLotNo;

    /** 本次绑定开始时间（解绑时累加 usage_minutes 的差值锚点）。 */
    @Column(name = "bound_at")
    private LocalDateTime boundAt;

    /** 停用原因（达上限自动置 HOLD 记「清洗上限」；人工停用记入参）。 */
    @Column(name = "hold_reason", length = 255)
    private String holdReason;

    /** 报废原因（SCRAPPED 必填）。 */
    @Column(name = "scrapped_reason", length = 255)
    private String scrappedReason;

    /** 最近一次清洗完成时间。 */
    @Column(name = "last_cleaned_at")
    private LocalDateTime lastCleanedAt;

    /** 首次投用时间。 */
    @Column(name = "first_use_at")
    private LocalDateTime firstUseAt;
}
