package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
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
 * 工单（Work Order）——生产订单在 MES 的执行单元。
 *
 * <p>只保留 MDS 工艺的<b>锚点</b>（flowCode + flowVersion + 投影行 id），
 * 不复制配方/ECN 全文；发工前校验投影状态 ACTIVE（方案 §4.2）。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_work_order", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_work_order_no", columnNames = {"work_order_no", "deleted"})
})
public class WorkOrder extends BaseDefData {

    @Column(name = "work_order_no", length = 64, nullable = false)
    private String workOrderNo;

    /** 聚合根 ID（不建 JPA 关联：跨聚合只持 ID，事务边界清晰）。 */
    @Column(name = "product_order_id", length = 64, nullable = false)
    private String productOrderId;

    @Column(name = "flow_code", length = 64, nullable = false)
    private String flowCode;

    @Column(name = "flow_version")
    private Long flowVersion;

    @Column(name = "flow_projection_id", length = 64)
    private String flowProjectionId;

    @Column(name = "site_code", length = 64)
    private String siteCode;

    @Column(name = "area_code", length = 64)
    private String areaCode;

    @Column(name = "bay_code", length = 64)
    private String bayCode;

    @Column(name = "stage_code", length = 64)
    private String stageCode;

    @Column(name = "qty_planned", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyPlanned;

    @Column(name = "qty_released", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyReleased = BigDecimal.ZERO;

    @Column(name = "qty_completed", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyCompleted = BigDecimal.ZERO;

    @Column(name = "qty_scrapped", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyScrapped = BigDecimal.ZERO;

    /** 已被未取消批次占用的数量（≤ qty_released）；拆批写锁守门用，不手改。 */
    @Column(name = "qty_lot_assigned", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyLotAssigned = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private WorkOrderStatus status;

    @Column(name = "scheduled_start_at")
    private LocalDateTime scheduledStartAt;

    @Column(name = "scheduled_end_at")
    private LocalDateTime scheduledEndAt;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "hold_reason", length = 64)
    private String holdReason;
}
