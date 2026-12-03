package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 批次履历（只追加）——质量追溯的事实源。
 *
 * <p>领域层禁止 update/delete 已写入的事件；重放/撤销都以新增一行表达，
 * 否则「Lot 曾经发生过什么」无法证明。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_lot_event")
public class LotEvent extends BaseDefData {

    public static final String CREATE = "CREATE";
    public static final String RELEASE = "RELEASE";
    public static final String CANCEL = "CANCEL";
    public static final String COMPLETE = "COMPLETE";
    public static final String SPLIT = "SPLIT";
    public static final String MERGE = "MERGE";

    @Column(name = "event_no", length = 64, nullable = false)
    private String eventNo;

    @Column(name = "lot_no", length = 64, nullable = false)
    private String lotNo;

    @Column(name = "event_type", length = 32, nullable = false)
    private String eventType;

    @Column(name = "from_status", length = 32)
    private String fromStatus;

    @Column(name = "to_status", length = 32)
    private String toStatus;

    @Column(name = "qty_delta", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyDelta = BigDecimal.ZERO;

    @Column(name = "reason_code", length = 64)
    private String reasonCode;

    @Column(name = "operator_id", length = 64)
    private String operatorId;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "payload_ref", length = 256)
    private String payloadRef;
}
