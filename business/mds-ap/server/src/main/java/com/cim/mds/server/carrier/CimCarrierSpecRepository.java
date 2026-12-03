package com.cim.mds.server.carrier;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 载具规格（Carrier Spec）仓储。 */
public interface CimCarrierSpecRepository extends JpaRepository<CimCarrierSpec, String> {

    Optional<CimCarrierSpec> findBySpecCodeAndDeletedFalse(String specCode);

    boolean existsBySpecCodeAndDeletedFalse(String specCode);

    /**
     * 列表：按类型/尺寸过滤（可空=全量）+ 关键字（规格码/名称模糊）。
     * 排序：规格码。
     */
    @Query("""
            select s from CimCarrierSpec s
             where s.deleted = false
               and (:type is null or s.carrierType = :type)
               and (:size is null or s.waferSize = :size)
               and (:kw is null
                    or lower(s.specCode) like lower(concat('%', :kw, '%'))
                    or lower(s.specName) like lower(concat('%', :kw, '%')))
             order by s.specCode asc
            """)
    List<CimCarrierSpec> search(@Param("type") String carrierType,
                                @Param("size") String waferSize,
                                @Param("kw") String keyword);
}
