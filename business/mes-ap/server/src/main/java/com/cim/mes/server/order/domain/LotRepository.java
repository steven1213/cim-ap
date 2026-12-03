package com.cim.mes.server.order.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 批次仓储。 */
public interface LotRepository extends JpaRepository<Lot, String> {

    Optional<Lot> findByLotNoAndDeletedFalse(String lotNo);

    List<Lot> findByWorkOrderIdAndDeletedFalse(String workOrderId);

    List<Lot> findByDeletedFalseOrderByCreateTimeDesc();

    List<Lot> findByLotClassAndDeletedFalseOrderByCreateTimeDesc(LotClass lotClass);
}
