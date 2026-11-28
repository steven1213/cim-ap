package com.cim.mds.server.wiprule;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 合批对齐规则仓储。 */
public interface CimBatchRuleRepository extends JpaRepository<CimBatchRule, String> {

    Optional<CimBatchRule> findByRuleCodeAndDeletedFalse(String ruleCode);

    boolean existsByRuleCodeAndDeletedFalse(String ruleCode);

    boolean existsByProductIdAndDeletedFalse(String productId);

    /**
     * 列表：启用过滤（可空=全量）+ 产品过滤（可空）+ 关键字（编码/产品编码模糊）。
     * 排序：规则编码。
     */
    @Query("""
            select b from CimBatchRule b
             where b.deleted = false
               and (:enabled is null or b.enabled = :enabled)
               and (:productId is null or b.productId = :productId)
               and (:kw is null or lower(b.ruleCode) like lower(concat('%', :kw, '%')))
             order by b.ruleCode asc
            """)
    List<CimBatchRule> search(@Param("enabled") Boolean enabled,
                              @Param("productId") String productId,
                              @Param("kw") String keyword);
}
