package com.cim.mes.server.order.domain;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** NPW 片源批次仓储（库存账入口）。 */
public interface NpwSourceLotRepository extends JpaRepository<NpwSourceLot, String> {

    Optional<NpwSourceLot> findBySourceLotNoAndDeletedFalse(String sourceLotNo);

    List<NpwSourceLot> findByDeletedFalseOrderByCreateTimeDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from NpwSourceLot s where s.sourceLotNo = :sourceLotNo and s.deleted = false")
    Optional<NpwSourceLot> findForUpdateBySourceLotNo(@Param("sourceLotNo") String sourceLotNo);
}
