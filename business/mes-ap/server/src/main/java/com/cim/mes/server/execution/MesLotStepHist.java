package com.cim.mes.server.execution;

import java.math.BigDecimal;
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
 * Move 事务链履历行（V8，路线执行设计 §2.1）——<b>只追加、不更新、不删除</b>
 * （行业铁律：报工/过站不可物理删除；返工语义 = 在历史链里再走一段，P2）。
 *
 * <p>每次四段事务 / HOLD / RELEASE 追加一行，携带「履历五要素」：
 * 步骤、设备/腔体、Recipe 版本、操作员、良废数量——缺一项追溯不完整。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_lot_step_hist")
public class MesLotStepHist extends BaseDefData {

    @Column(name = "lot_id", length = 64, nullable = false)
    private String lotId;

    @Column(name = "lot_no", length = 64, nullable = false)
    private String lotNo;

    @Column(name = "step_no")
    private Integer stepNo;

    @Column(name = "operation_code", length = 64)
    private String operationCode;

    @Column(name = "step_name", length = 128)
    private String stepName;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", length = 16, nullable = false)
    private StepEventType eventType;

    /** 五要素：设备。 */
    @Column(name = "eqp_id", length = 64)
    private String eqpId;

    /** 五要素：腔体。 */
    @Column(name = "chamber_id", length = 64)
    private String chamberId;

    /** 五要素：配方。 */
    @Column(name = "recipe_id", length = 128)
    private String recipeId;

    @Column(name = "recipe_version", length = 64)
    private String recipeVersion;

    /** 五要素：操作员。 */
    @Column(name = "user_id", length = 64)
    private String userId;

    /** 五要素：参数（JSON 数组 [{key,value}] 字符串）。 */
    @Column(name = "param_json", length = 2048)
    private String paramJson;

    @Column(name = "qty_good", precision = 18, scale = 4)
    private BigDecimal qtyGood;

    @Column(name = "qty_scrap", precision = 18, scale = 4)
    private BigDecimal qtyScrap;

    @Column(name = "scrap_reason", length = 255)
    private String scrapReason;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;
}
