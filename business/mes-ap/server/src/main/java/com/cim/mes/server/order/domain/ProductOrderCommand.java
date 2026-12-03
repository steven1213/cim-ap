package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 生产订单统一写入命令。
 *
 * <p>本地 Controller 与 ERP ACL 都构造同一个 Command 调用
 * {@link ProductOrderService}，从结构上杜绝"两套创建逻辑"。</p>
 *
 * @param source            LOCAL / ERP
 * @param externalSystem    外部系统标识（ERP 来源必填）
 * @param externalOrderNo   外部订单号（ERP 来源必填）
 * @param externalLineNo    外部行号，缺省 "1"
 * @param externalVersion   外部变更序号（单调门）
 * @param orderName         订单名称（可读标题）
 * @param productCode       MES/MDS 侧产品编码（ACL 已映射）
 * @param productVersion    产品版本（可空，派工时按 Projection 解析）
 * @param productDescription 产品描述快照（下单时点，不跨域直引）
 * @param qtyOrdered        计划数量
 * @param uom               单位（已映射）
 * @param priority          优先级（已映射）
 * @param dueAt             交期（对上游承诺）
 * @param plannedStartAt    计划开工时间（可空，缺省按交期派生）
 * @param plannedEndAt      计划完工时间（可空，缺省按交期兜底）
 * @param action            UPSERT / CANCEL
 * @param sourcePayloadRef  原始报文引用（只存引用）
 */
public record ProductOrderCommand(
        OrderSource source,
        String externalSystem,
        String externalOrderNo,
        String externalLineNo,
        Long externalVersion,
        String orderName,
        String productCode,
        String productVersion,
        String productDescription,
        BigDecimal qtyOrdered,
        String uom,
        Integer priority,
        LocalDateTime dueAt,
        LocalDateTime plannedStartAt,
        LocalDateTime plannedEndAt,
        String action,
        String sourcePayloadRef) {

    public static final String ACTION_UPSERT = "UPSERT";
    public static final String ACTION_CANCEL = "CANCEL";

    public String defaultLineNo() {
        return externalLineNo == null || externalLineNo.isBlank() ? "1" : externalLineNo;
    }
}
