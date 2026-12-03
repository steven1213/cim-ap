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
 * 生产订单（Product Order）——"生产什么/多少/何时交"的授权单。
 *
 * <p>本地创建与 ERP 下发共用本实体；{@code source} 只是来源字段。
 * 外部业务幂等键 = (source, external_system, external_order_no, external_line_no)，
 * 行号缺省 "1"；{@code external_version} 单调门防乱序回退。
 * Site 属于执行层，只在 WorkOrder 上维护，不下沉到生产订单。
 * 设计依据：docs/business/mes-ap/server/product-order-work-order-design.md §3.1。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_product_order", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_product_order_no", columnNames = {"order_no", "deleted"}),
        @UniqueConstraint(name = "uk_mes_product_order_ext", columnNames = {
                "source", "external_system", "external_order_no", "external_line_no", "deleted"})
})
public class ProductOrder extends BaseDefData {

    /** MES 自生成订单号（本地与 ERP 来源同规则）。 */
    @Column(name = "order_no", length = 64, nullable = false)
    private String orderNo;

    /** 订单名称（可读标题；本地手填或 ERP 下发）。 */
    @Column(name = "order_name", length = 128)
    private String orderName;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 16, nullable = false)
    private OrderSource source;

    @Column(name = "external_system", length = 64)
    private String externalSystem;

    @Column(name = "external_order_no", length = 64)
    private String externalOrderNo;

    /** ERP 订单行号；缺省 "1"（已确认 C：订单行粒度）。 */
    @Column(name = "external_line_no", length = 32)
    private String externalLineNo;

    /** ERP 变更序号；本地订单为 null。 */
    @Column(name = "external_version")
    private Long externalVersion;

    @Column(name = "product_code", length = 64, nullable = false)
    private String productCode;

    @Column(name = "product_version", length = 32)
    private String productVersion;

    /** 产品描述快照（下单时点从产品主数据/ERP 带入，不跨域直引）。 */
    @Column(name = "product_description", length = 512)
    private String productDescription;

    @Column(name = "qty_ordered", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyOrdered;

    @Column(name = "uom", length = 16, nullable = false)
    private String uom;

    @Column(name = "priority")
    private Integer priority;

    /** 交期（对上游承诺；与计划开工/完工窗口独立）。 */
    @Column(name = "due_at")
    private LocalDateTime dueAt;

    /** 计划开工时间（可独立维护；未传时由领域服务按交期派生）。 */
    @Column(name = "planned_start_at")
    private LocalDateTime plannedStartAt;

    /** 计划完工时间（可独立维护；未传时按交期兜底）。 */
    @Column(name = "planned_end_at")
    private LocalDateTime plannedEndAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private ProductOrderStatus status;

    @Column(name = "hold_reason", length = 64)
    private String holdReason;

    @Column(name = "cancel_reason", length = 64)
    private String cancelReason;

    @Column(name = "remark", length = 512)
    private String remark;

    /** 已拆工单数量（工单事务更新，禁止手改）。 */
    @Column(name = "qty_assigned", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyAssigned = BigDecimal.ZERO;

    /** 完工数量汇总（派生）。 */
    @Column(name = "qty_completed", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyCompleted = BigDecimal.ZERO;

    /** 报废数量汇总（派生）。 */
    @Column(name = "qty_scrapped", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyScrapped = BigDecimal.ZERO;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    /** 原始 ERP 报文引用；报文本体只在 inbox/审计里，不进领域主表。 */
    @Column(name = "source_payload_ref", length = 256)
    private String sourcePayloadRef;
}
