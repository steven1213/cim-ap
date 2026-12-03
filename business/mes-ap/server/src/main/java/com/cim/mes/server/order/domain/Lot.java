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
 * 批次（Lot）——工单之下的 WIP 最小追溯单元。
 *
 * <p>只持有工单 ID 与单号快照（跨聚合不建 JPA 关联）；产品/工艺锚点从工单继承，
 * 不复制 MDS 配方全文。批次号创建后不可改，履历只追加不改。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_lot", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_lot_no", columnNames = {"lot_no", "deleted"})
})
public class Lot extends BaseDefData {

    @Column(name = "lot_no", length = 64, nullable = false)
    private String lotNo;

    /** 单表分流：PRODUCT / ENGINEERING / NPW；决定数量账与生命周期走哪条链。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "lot_class", length = 32, nullable = false)
    private LotClass lotClass = LotClass.PRODUCT;

    @Enumerated(EnumType.STRING)
    @Column(name = "lot_type", length = 32, nullable = false)
    private LotType lotType;

    /** 产品批次必填；NPW 批次为空（不挂工单，数量从片源批次扣）。 */
    @Column(name = "work_order_id", length = 64)
    private String workOrderId;

    @Column(name = "work_order_no", length = 64)
    private String workOrderNo;

    @Column(name = "product_order_no", length = 64)
    private String productOrderNo;

    @Column(name = "product_code", length = 64)
    private String productCode;

    @Column(name = "product_version", length = 32)
    private String productVersion;

    @Column(name = "flow_code", length = 64)
    private String flowCode;

    @Column(name = "flow_version")
    private Long flowVersion;

    @Column(name = "current_operation_code", length = 64)
    private String currentOperationCode;

    /** 批次数量（半导体以片数计），占用工单已发工数量。 */
    @Column(name = "qty", precision = 18, scale = 4, nullable = false)
    private BigDecimal qty;

    @Column(name = "uom", length = 16, nullable = false)
    private String uom;

    @Column(name = "qty_completed", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyCompleted = BigDecimal.ZERO;

    @Column(name = "qty_scrapped", precision = 18, scale = 4, nullable = false)
    private BigDecimal qtyScrapped = BigDecimal.ZERO;

    @Column(name = "carrier_id", length = 64)
    private String carrierId;

    @Column(name = "slot_count")
    private Integer slotCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private LotStatus status;

    @Column(name = "hold_reason", length = 64)
    private String holdReason;

    @Column(name = "cancel_reason", length = 64)
    private String cancelReason;

    @Column(name = "quality_result", length = 32)
    private String qualityResult;

    // ---------------------------------------------------------------- 执行上下文（路线执行设计 §2.1）

    /** 步内子状态：IDLE 待进站 / TRACKED_IN 已上机（执行域写，订单域不解读）。 */
    @Column(name = "step_state", length = 16, nullable = false)
    private String stepState = "IDLE";

    /** TrackIn 设备（TrackOut 一致性校验 + 履历缺省值）。 */
    @Column(name = "track_in_eqp_id", length = 64)
    private String trackInEqpId;

    /** TrackIn 腔体。 */
    @Column(name = "track_in_chamber_id", length = 64)
    private String trackInChamberId;

    /** TrackIn 时间。 */
    @Column(name = "track_in_at")
    private LocalDateTime trackInAt;

    /** Split/Merge 谱系锚点：P0 只留列不写，P2 拆合批启用。 */
    @Column(name = "parent_lot_id", length = 64)
    private String parentLotId;

    @Column(name = "genealogy_root_id", length = 64)
    private String genealogyRootId;

    @Column(name = "incoming_lot_no", length = 64)
    private String incomingLotNo;

    @Column(name = "material_lot_no", length = 64)
    private String materialLotNo;

    @Column(name = "scheduled_start_at")
    private LocalDateTime scheduledStartAt;

    @Column(name = "scheduled_end_at")
    private LocalDateTime scheduledEndAt;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "remark", length = 512)
    private String remark;

    @Column(name = "source_payload_ref", length = 256)
    private String sourcePayloadRef;

    // —— NPW 专属字段：PRODUCT 批次留空；单表按 lot_class 分流，共用履历/载具/WIP 基础设施 ——

    /** NPW 类型：MONITOR / FURNACE_MONITOR / SEASON / DUMMY / SOURCE。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "npw_type", length = 32)
    private NpwType npwType;

    /** 片源批次号：建批时扣减其 qty_available，取消时归还。 */
    @Column(name = "source_lot_no", length = 64)
    private String sourceLotNo;

    /** NPW 生命周期阶段：PREPARE / WAIT_INUSE / IN_USE / AFTER_INUSE / SCRAPPED。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "npw_stage", length = 32)
    private NpwStage npwStage;

    /** 触发来源：DAILY_MONITOR / WITH_WAFER / IDLE_SEASON / RECIPE_CHANGE / FILLER / MANUAL。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", length = 32)
    private NpwTriggerType triggerType;

    @Column(name = "requester", length = 64)
    private String requester;

    @Column(name = "purpose", length = 128)
    private String purpose;

    @Column(name = "equipment_id", length = 64)
    private String equipmentId;

    @Column(name = "chamber_id", length = 64)
    private String chamberId;

    @Column(name = "recipe_id", length = 64)
    private String recipeId;

    @Column(name = "recipe_version", length = 32)
    private String recipeVersion;

    /** 监控结果：PASS / FAIL / OOC；本轮只留列，不驱动状态。 */
    @Column(name = "monitor_result", length = 32)
    private String monitorResult;

    @Column(name = "measurement_ref", length = 256)
    private String measurementRef;

    @Column(name = "reused_count")
    private Integer reusedCount = 0;

    @Column(name = "recycled_count")
    private Integer recycledCount = 0;

    @Column(name = "max_reuse_count")
    private Integer maxReuseCount;

    @Column(name = "max_recycle_count")
    private Integer maxRecycleCount;

    @Column(name = "downgrade_from", length = 32)
    private String downgradeFrom;

    @Column(name = "downgrade_to", length = 32)
    private String downgradeTo;

    /** NPW 批次自身可用片数；产品批次为空。 */
    @Column(name = "qty_available", precision = 18, scale = 4)
    private BigDecimal qtyAvailable;

    @Column(name = "in_use_at")
    private LocalDateTime inUseAt;

    @Column(name = "recycled_at")
    private LocalDateTime recycledAt;
}
