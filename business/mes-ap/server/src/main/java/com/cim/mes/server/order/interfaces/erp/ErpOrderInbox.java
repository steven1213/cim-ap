package com.cim.mes.server.order.interfaces.erp;

import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * ERP 集成待办箱：翻译失败 / 业务冲突落这里，人工修复后重放。
 *
 * <p>坏报文不丢、不无限重试、不污染领域表。唯一键为业务键 + 版本，
 * 重放同一版本只更新同一条 case。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_order_inbox", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_order_inbox_key", columnNames = {
                "source_system", "external_order_no", "external_line_no", "external_version", "deleted"})
})
public class ErpOrderInbox extends BaseDefData {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RESOLVED = "RESOLVED";
    public static final String STATUS_DISCARDED = "DISCARDED";

    @Column(name = "case_no", length = 64, nullable = false)
    private String caseNo;

    @Column(name = "source_system", length = 64, nullable = false)
    private String sourceSystem;

    @Column(name = "external_order_no", length = 64, nullable = false)
    private String externalOrderNo;

    @Column(name = "external_line_no", length = 32, nullable = false)
    private String externalLineNo;

    @Column(name = "external_version", nullable = false)
    private Long externalVersion;

    @Column(name = "event_id", length = 64)
    private String eventId;

    @Column(name = "raw_payload", length = 4000)
    private String rawPayload;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 512)
    private String errorMessage;

    @Column(name = "status", length = 32, nullable = false)
    private String status;

    @Column(name = "retry_count", nullable = false)
    private Integer retryCount = 0;

    @Column(name = "resolved_by", length = 64)
    private String resolvedBy;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;
}
