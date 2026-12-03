package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.cim.core.port.IdGenerator;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 生产订单领域服务——MES 本地创建与 ERP 下发的<b>唯一写入口</b>。
 *
 * <p>来源/事件只是入参差异；领域规则（状态机、版本单调、数量边界）只在这里有一份。
 * 出站事件经 {@link OrderEventPort} 交给 ACL，领域层零 ERP 感知。</p>
 */
@Service
@RequiredArgsConstructor
public class ProductOrderService {

    /** 消费结果（供 ACL/测试断言，不作为 API 暴露）。 */
    public enum IngestOutcome { CREATED, UPDATED, CANCELLED, SKIPPED }

    private final ProductOrderRepository repository;
    private final WorkOrderRepository workOrderRepository;
    private final IdGenerator idGenerator;
    private final OrderProperties properties;
    private final OrderEventPort eventPort;

    /** 本地创建：DRAFT，需显式确认后才可拆工单。 */
    @Transactional
    public ProductOrder createLocal(ProductOrderCommand cmd) {
        validate(cmd);
        ProductOrder order = newOrder(cmd, OrderSource.LOCAL, ProductOrderStatus.DRAFT);
        return repository.save(order);
    }

    /**
     * 本地草稿更新：仅 LOCAL 来源 + DRAFT 状态可改；ERP 下发的订单一律拒绝（2004）。
     *
     * <p>已确认/在制/完工的订单不是「意图」而是「执行事实」，改动会破坏数量守恒，
     * 必须走状态机动作（取消后重开），不走本方法。</p>
     */
    @Transactional
    public ProductOrder updateLocal(String orderNo, ProductOrderCommand cmd) {
        ProductOrder order = require(orderNo);
        if (order.getSource() != OrderSource.LOCAL) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.order.erpReadonly", orderNo);
        }
        if (order.getStatus() != ProductOrderStatus.DRAFT) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.order.statusInvalid", orderNo);
        }
        validate(cmd);
        copyIntent(cmd, order);
        return repository.save(order);
    }

    /** 列出订单（前端表格）。 */
    @Transactional(readOnly = true)
    public List<ProductOrder> list() {
        return repository.findByDeletedFalseOrderByCreateTimeDesc();
    }

    @Transactional(readOnly = true)
    public ProductOrder require(String orderNo) {
        return repository.findByOrderNoAndDeletedFalse(orderNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.order.notFound", orderNo));
    }

    /** 拆单/撤销回退专用：同事务对订单聚合加写锁，防止并发拆单越过数量上限。 */
    @Transactional
    public ProductOrder requireForUpdate(String orderNo) {
        return repository.findForUpdateByOrderNo(orderNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.order.notFound", orderNo));
    }

    /** 按聚合 id 取订单（工单持有的是 id，不是 orderNo——两者不可混用）。 */
    @Transactional(readOnly = true)
    public ProductOrder requireById(String id) {
        return repository.findById(id)
                .filter(o -> !Boolean.TRUE.equals(o.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.order.notFound", id));
    }

    /** DRAFT / RECEIVED → CONFIRMED；同事务发状态事件。 */
    @Transactional
    public ProductOrder confirm(String orderNo) {
        ProductOrder order = require(orderNo);
        if (order.getStatus() != ProductOrderStatus.DRAFT && order.getStatus() != ProductOrderStatus.RECEIVED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.order.statusInvalid", orderNo);
        }
        order.setStatus(ProductOrderStatus.CONFIRMED);
        order.setConfirmedAt(LocalDateTime.now());
        repository.save(order);
        eventPort.productOrderStatus(order, "CONFIRMED");
        return order;
    }

    /** 取消：已完工/已关闭不允许；有在制工单时拒绝（状态机约束）。 */
    @Transactional
    public ProductOrder cancel(String orderNo, String reason) {
        ProductOrder order = require(orderNo);
        if (order.getStatus() == ProductOrderStatus.COMPLETED || order.getStatus() == ProductOrderStatus.CLOSED
                || order.getStatus() == ProductOrderStatus.CANCELLED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.order.statusInvalid", orderNo);
        }
        boolean activeWo = workOrderRepository.findByProductOrderIdAndDeletedFalse(order.getId()).stream()
                .anyMatch(w -> w.getStatus() != WorkOrderStatus.CANCELLED && w.getStatus() != WorkOrderStatus.COMPLETED);
        if (activeWo) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.order.activeWorkOrders", orderNo);
        }
        order.setStatus(ProductOrderStatus.CANCELLED);
        order.setCancelReason(reason);
        order.setClosedAt(LocalDateTime.now());
        repository.save(order);
        eventPort.productOrderStatus(order, "CANCELLED");
        return order;
    }

    /**
     * ERP 下发（UPSERT / CANCEL）：幂等键 + 版本单调门 + 可修改状态门。
     *
     * <p>旧版本/重复版本直接 SKIPPED，不抛异常（否则 at-least-once 会无限重试）。
     * IN_PROGRESS 后改数量属业务冲突，抛 BizException → ACL 写 inbox 人工处理。</p>
     */
    @Transactional
    public IngestOutcome applyErp(ProductOrderCommand cmd) {
        String lineNo = cmd.defaultLineNo();
        Optional<ProductOrder> found = repository
                .findByExternalSystemAndExternalOrderNoAndExternalLineNoAndDeletedFalse(
                        cmd.externalSystem(), cmd.externalOrderNo(), lineNo);

        if (found.isPresent()) {
            ProductOrder order = found.get();
            long incoming = cmd.externalVersion() == null ? 0L : cmd.externalVersion();
            long local = order.getExternalVersion() == null ? -1L : order.getExternalVersion();
            if (incoming <= local) {
                return IngestOutcome.SKIPPED;
            }
            if (ProductOrderCommand.ACTION_CANCEL.equals(cmd.action())) {
                cancelInternal(order, "ERP CANCEL");
                return IngestOutcome.CANCELLED;
            }
            if (!canModify(order.getStatus())) {
                throw BizException.of(BizCode.OPERATION_NOT_ALLOWED,
                        "mes.biz.order.statusInvalid", order.getOrderNo());
            }
            if (cmd.qtyOrdered().compareTo(order.getQtyAssigned()) < 0) {
                throw BizException.of(BizCode.DATA_CONFLICT,
                        "mes.biz.order.qtyBelowAssigned", order.getOrderNo());
            }
            copyIntent(cmd, order);
            order.setExternalVersion(incoming);
            repository.save(order);
            eventPort.productOrderStatus(order, "ERP_UPDATED");
            return IngestOutcome.UPDATED;
        }

        if (ProductOrderCommand.ACTION_CANCEL.equals(cmd.action())) {
            throw BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.order.notFound",
                    cmd.externalOrderNo() + "/" + lineNo);
        }
        ProductOrderStatus initial = properties.isAutoConfirm()
                ? ProductOrderStatus.CONFIRMED : ProductOrderStatus.RECEIVED;
        ProductOrder order = newOrder(cmd, OrderSource.ERP, initial);
        order.setExternalVersion(cmd.externalVersion());
        repository.save(order);
        eventPort.productOrderStatus(order, "ERP_CREATED");
        return IngestOutcome.CREATED;
    }

    /** 供 WorkOrderService 回写数量汇总（同事务；撤销时 deltaAssigned 为负）。 */
    @Transactional
    public void recordWorkOrder(String orderNo, BigDecimal deltaAssigned, BigDecimal deltaCompleted,
                                BigDecimal deltaScrapped) {
        ProductOrder order = requireForUpdate(orderNo);
        BigDecimal nextAssigned = order.getQtyAssigned().add(deltaAssigned);
        if (nextAssigned.signum() < 0) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.order.qtyBelowAssigned", orderNo);
        }
        if (nextAssigned.compareTo(order.getQtyOrdered()) > 0) {
            throw BizException.of(BizCode.DATA_CONFLICT, "mes.biz.order.qtyExceeded", orderNo);
        }
        order.setQtyAssigned(nextAssigned);
        order.setQtyCompleted(order.getQtyCompleted().add(deltaCompleted));
        order.setQtyScrapped(order.getQtyScrapped().add(deltaScrapped));
        if (order.getStatus() == ProductOrderStatus.CONFIRMED && deltaAssigned.signum() > 0) {
            order.setStatus(ProductOrderStatus.IN_PROGRESS);
        }
        // 最后一张工单撤销后，订单回到可拆状态（IN_PROGRESS 只是「已有占用」的执行态）
        if (order.getStatus() == ProductOrderStatus.IN_PROGRESS && deltaAssigned.signum() < 0
                && nextAssigned.signum() == 0) {
            order.setStatus(ProductOrderStatus.CONFIRMED);
        }
        // 完工量/报废量任一有增量才判完工（全报废场景 deltaCompleted=0 也算交账；
        // 拆单/撤销走的是 deltaAssigned，不会误触）
        if (order.getQtyCompleted().add(order.getQtyScrapped()).compareTo(order.getQtyOrdered()) >= 0
                && (deltaCompleted.signum() > 0 || deltaScrapped.signum() > 0)) {
            order.setStatus(ProductOrderStatus.COMPLETED);
            order.setClosedAt(LocalDateTime.now());
            eventPort.productOrderStatus(order, "COMPLETED");
        }
        repository.save(order);
    }

    private void cancelInternal(ProductOrder order, String reason) {
        order.setStatus(ProductOrderStatus.CANCELLED);
        order.setCancelReason(reason);
        order.setClosedAt(LocalDateTime.now());
        repository.save(order);
        eventPort.productOrderStatus(order, "CANCELLED");
    }

    private ProductOrder newOrder(ProductOrderCommand cmd, OrderSource source, ProductOrderStatus status) {
        String id = idGenerator.nextId();
        ProductOrder order = new ProductOrder();
        order.setId(id);
        order.setOrderNo("PO-" + id);
        order.setSource(source);
        order.setStatus(status);
        if (source == OrderSource.ERP) {
            order.setExternalSystem(cmd.externalSystem());
            order.setExternalOrderNo(cmd.externalOrderNo());
            order.setExternalLineNo(cmd.defaultLineNo());
            order.setSourcePayloadRef(cmd.sourcePayloadRef());
        }
        copyIntent(cmd, order);
        if (status == ProductOrderStatus.CONFIRMED) {
            order.setConfirmedAt(LocalDateTime.now());
        }
        return order;
    }

    private static void copyIntent(ProductOrderCommand cmd, ProductOrder order) {
        order.setOrderName(cmd.orderName());
        order.setProductCode(cmd.productCode());
        order.setProductVersion(cmd.productVersion());
        order.setProductDescription(cmd.productDescription());
        order.setQtyOrdered(cmd.qtyOrdered());
        order.setUom(cmd.uom());
        order.setPriority(cmd.priority());
        order.setDueAt(cmd.dueAt());
        // 计划窗口可独立维护；未显式传入时才按交期兜底（既有 ERP 报文可不带这两个字段）。
        order.setPlannedStartAt(cmd.plannedStartAt() != null
                ? cmd.plannedStartAt()
                : (cmd.dueAt() == null ? null : cmd.dueAt().minusDays(1)));
        order.setPlannedEndAt(cmd.plannedEndAt() != null ? cmd.plannedEndAt() : cmd.dueAt());
    }

    private static boolean canModify(ProductOrderStatus status) {
        return status == ProductOrderStatus.DRAFT || status == ProductOrderStatus.RECEIVED
                || status == ProductOrderStatus.CONFIRMED;
    }

    private static void validate(ProductOrderCommand cmd) {
        if (cmd.productCode() == null || cmd.productCode().isBlank()) {
            throw BizException.paramInvalid("productCode");
        }
        if (cmd.qtyOrdered() == null || cmd.qtyOrdered().signum() <= 0) {
            throw BizException.paramInvalid("qtyOrdered");
        }
        if (cmd.uom() == null || cmd.uom().isBlank()) {
            throw BizException.paramInvalid("uom");
        }
    }
}
