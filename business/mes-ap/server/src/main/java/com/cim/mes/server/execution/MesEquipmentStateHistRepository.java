package com.cim.mes.server.execution;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 设备状态履历仓储（append-only，只查不写）。 */
public interface MesEquipmentStateHistRepository extends JpaRepository<MesEquipmentStateHist, String> {

    List<MesEquipmentStateHist> findByEquipmentCodeAndDeletedFalseOrderByOccurredAtAscIdAsc(
            String equipmentCode);
}
