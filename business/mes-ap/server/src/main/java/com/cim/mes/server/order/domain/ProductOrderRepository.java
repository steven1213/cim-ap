package com.cim.mes.server.order.domain;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 生产订单仓储（聚合根入口）。 */
public interface ProductOrderRepository extends JpaRepository<ProductOrder, String> {

    Optional<ProductOrder> findByOrderNoAndDeletedFalse(String orderNo);

    /** 拆单/撤销回退必须锁住聚合根，杜绝并发下累计数量越过订单总量。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ProductOrder p where p.orderNo = :orderNo and p.deleted = false")
    Optional<ProductOrder> findForUpdateByOrderNo(@Param("orderNo") String orderNo);

    Optional<ProductOrder> findByExternalSystemAndExternalOrderNoAndExternalLineNoAndDeletedFalse(
            String externalSystem, String externalOrderNo, String externalLineNo);

    List<ProductOrder> findByDeletedFalseOrderByCreateTimeDesc();
}
