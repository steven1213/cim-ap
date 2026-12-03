package com.cim.mes.server.order.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 批次履历仓储（只读 + 追加，不提供业务删除口）。 */
public interface LotEventRepository extends JpaRepository<LotEvent, String> {

    List<LotEvent> findByLotNoAndDeletedFalseOrderByOccurredAtAsc(String lotNo);
}
