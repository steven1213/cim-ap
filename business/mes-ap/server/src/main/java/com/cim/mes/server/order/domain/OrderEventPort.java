package com.cim.mes.server.order.domain;

/**
 * 出站事件端口（领域层只认端口，不认 ERP/MQ）。
 *
 * <p>实现放在 {@code order/interfaces/erp} 防腐层：由它把领域状态翻译成 ERP DTO 并入 outbox。
 * MQ 未装配时实现 no-op（改用 ObjectProvider 而非注册 NoOp bean）。</p>
 */
public interface OrderEventPort {

    /** 生产订单状态变化（同事务写 outbox）。 */
    void productOrderStatus(ProductOrder order, String reason);
}
