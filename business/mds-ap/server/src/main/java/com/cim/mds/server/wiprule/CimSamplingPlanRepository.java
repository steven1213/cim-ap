package com.cim.mds.server.wiprule;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 抽检计划仓储。 */
public interface CimSamplingPlanRepository extends JpaRepository<CimSamplingPlan, String> {

    boolean existsByPlanCodeAndDeletedFalse(String planCode);

    /**
     * 列表：关键字（编码/名称模糊）。
     * 排序：编码升序。
     */
    @Query("""
            select p from CimSamplingPlan p
             where p.deleted = false
               and (:kw is null
                    or lower(p.planCode) like lower(concat('%', :kw, '%'))
                    or lower(p.planName) like lower(concat('%', :kw, '%')))
             order by p.planCode asc
            """)
    List<CimSamplingPlan> search(@Param("kw") String keyword);
}
