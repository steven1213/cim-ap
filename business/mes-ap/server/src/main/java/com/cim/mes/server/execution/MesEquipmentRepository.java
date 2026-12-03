package com.cim.mes.server.execution;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** 设备投影仓储（设备执行域设计 §2.2）。 */
public interface MesEquipmentRepository extends JpaRepository<MesEquipment, String> {

    Optional<MesEquipment> findByEquipmentCodeAndDeletedFalse(String equipmentCode);

    List<MesEquipment> findByDeletedFalseOrderByEquipmentCodeAsc();

    /**
     * 写锁读（TrackIn 校验链与状态联动用）——状态切换与互斥检查都在同一事务的
     * 锁保护下进行（锁序：Lot → Equipment，无反向环）。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from MesEquipment e where e.equipmentCode = :code and e.deleted = false")
    Optional<MesEquipment> findForUpdateByEquipmentCode(@Param("code") String code);
}
