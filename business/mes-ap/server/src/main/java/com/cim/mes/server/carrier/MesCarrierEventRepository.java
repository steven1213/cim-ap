package com.cim.mes.server.carrier;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 载具履历仓储（只读查询；写入只经 Recorder 单点）。 */
public interface MesCarrierEventRepository extends JpaRepository<MesCarrierEvent, String> {

    List<MesCarrierEvent> findByCarrierNoAndDeletedFalseOrderByOccurredAtAscIdAsc(String carrierNo);
}
