package com.cim.mes.server.carrier;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** 载具实例仓储。绑定/解绑/清洗等计数账操作必须走写锁（findForUpdate）。 */
public interface MesCarrierRepository extends JpaRepository<MesCarrier, String> {

    java.util.Optional<MesCarrier> findByCarrierNoAndDeletedFalse(String carrierNo);

    boolean existsByCarrierNoAndDeletedFalse(String carrierNo);

    /** 计数账写锁：绑定/解绑/清洗等会改数量账的操作必须经此读取（PESSIMISTIC_WRITE）。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from MesCarrier c where c.carrierNo = :carrierNo and c.deleted = false")
    java.util.Optional<MesCarrier> findForUpdateByCarrierNo(@Param("carrierNo") String carrierNo);

    /**
     * 列表：按规格/状态过滤（可空=全量）+ 关键字（实例号/绑定批次模糊）。
     * 排序：实例号。
     */
    @Query("""
            select c from MesCarrier c
             where c.deleted = false
               and (:specCode is null or c.specCode = :specCode)
               and (:status is null or c.status = :status)
               and (:kw is null
                    or lower(c.carrierNo) like lower(concat('%', :kw, '%'))
                    or lower(c.currentLotNo) like lower(concat('%', :kw, '%')))
             order by c.carrierNo asc
            """)
    List<MesCarrier> search(@Param("specCode") String specCode,
                            @Param("status") String status,
                            @Param("kw") String keyword);

    /**
     * 批量创建流水锚点：取该规格现有最大实例号（同前缀同规格 5 位流水定宽，
     * 字符串 max 即数值 max；无该规格实例返回 null）。
     */
    @Query("select max(c.carrierNo) from MesCarrier c "
            + "where c.deleted = false and c.specCode = :specCode and c.carrierNo like concat(:prefix, '%')")
    String findMaxCarrierNo(@Param("prefix") String prefix, @Param("specCode") String specCode);
}
