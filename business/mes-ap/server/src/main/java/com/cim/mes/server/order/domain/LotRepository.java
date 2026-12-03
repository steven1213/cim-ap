package com.cim.mes.server.order.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** 批次仓储。 */
public interface LotRepository extends JpaRepository<Lot, String> {

    Optional<Lot> findByLotNoAndDeletedFalse(String lotNo);

    List<Lot> findByWorkOrderIdAndDeletedFalse(String workOrderId);

    List<Lot> findByDeletedFalseOrderByCreateTimeDesc();

    List<Lot> findByLotClassAndDeletedFalseOrderByCreateTimeDesc(LotClass lotClass);

    /**
     * 执行事务写锁（路线执行设计 §2.3）：指针/数量账变更一律经此读取
     * （延续订单域写锁纪律；锁序 Lot→WO，与订单域 PO/WO 无反向环）。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lot l where l.id = :id and l.deleted = false")
    Optional<Lot> findForUpdateById(@Param("id") String id);

    /** 执行域按批次号写锁读（路线执行设计 §2.3）。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lot l where l.lotNo = :lotNo and l.deleted = false")
    Optional<Lot> findForUpdateByLotNo(@Param("lotNo") String lotNo);

    /** 设备互斥占用检查（设备执行域设计 §3.1④）：该设备上仍在机（TRACKED_IN）的其他批次。 */
    List<Lot> findByTrackInEqpIdAndStepStateAndIdNotAndDeletedFalse(
            String trackInEqpId, String stepState, String idNot);
}
