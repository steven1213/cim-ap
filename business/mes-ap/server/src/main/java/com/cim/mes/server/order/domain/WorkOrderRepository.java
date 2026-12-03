package com.cim.mes.server.order.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** 工单仓储。 */
public interface WorkOrderRepository extends JpaRepository<WorkOrder, String> {

    Optional<WorkOrder> findByWorkOrderNoAndDeletedFalse(String workOrderNo);

    /** 拆批占用守门：覆盖「查待占量 → 建批 → 回写」整段，防并发超建。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from WorkOrder w where w.workOrderNo = :workOrderNo and w.deleted = false")
    Optional<WorkOrder> findForUpdateByWorkOrderNo(@Param("workOrderNo") String workOrderNo);

    List<WorkOrder> findByProductOrderIdAndDeletedFalse(String productOrderId);

    List<WorkOrder> findByDeletedFalseOrderByCreateTimeDesc();
}
