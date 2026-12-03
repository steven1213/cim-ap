package com.cim.mes.server.carrier;

import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 载具履历——只追加不可涂改（V7，载具管理设计 v2 §3.5）。
 *
 * <p>单点写入口 {@link MesCarrierEventRecorder}；无更新/删除路径（JPA 层面无
 * 业务方法触达），状态流转与阈值告警全部以新增行表达。detail 存 JSON 字符串
 * （如 {reason, lotNo, threshold}），结构由写入方自持。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_carrier_event")
public class MesCarrierEvent extends BaseDefData {

    /** 载具实例号（字符串引用，一物一码）。 */
    @Column(name = "carrier_no", length = 64, nullable = false)
    private String carrierNo;

    /** 事件类型（见 {@link CarrierEventType}）。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", length = 32, nullable = false)
    private CarrierEventType eventType;

    /** 关联批次（BIND/UNBIND/告警时可空）。 */
    @Column(name = "lot_no", length = 64)
    private String lotNo;

    /** 流转前状态。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "before_status", length = 32)
    private CarrierStatus beforeStatus;

    /** 流转后状态。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "after_status", length = 32)
    private CarrierStatus afterStatus;

    /** 明细 JSON（写入方自持结构；如告警阈值/原因码）。 */
    @Column(name = "detail", length = 1024)
    private String detail;

    /** 发生时间。 */
    @Column(name = "occurred_at")
    private LocalDateTime occurredAt;
}
