package com.cim.mds.server.wiprule;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 派工优先级等级仓储。 */
public interface CimLotPriorityRepository extends JpaRepository<CimLotPriority, String> {

    Optional<CimLotPriority> findByPriorityCodeAndDeletedFalse(String priorityCode);

    boolean existsByPriorityCodeAndDeletedFalse(String priorityCode);

    /** 默认等级候选（应用层排除自身后取用——同事务 auto-flush 可能连当前实体一并返回）。 */
    List<CimLotPriority> findAllByDefaultFlagTrueAndDeletedFalse();

    /**
     * 列表：启用过滤（可空=全量）+ 关键字（编码/名称模糊）。
     * 排序：分值降序（派工第一排序键的直观回显）。
     */
    @Query("""
            select p from CimLotPriority p
             where p.deleted = false
               and (:enabled is null or p.enabled = :enabled)
               and (:kw is null
                    or lower(p.priorityCode) like lower(concat('%', :kw, '%'))
                    or lower(p.priorityName) like lower(concat('%', :kw, '%')))
             order by p.score desc, p.priorityCode asc
            """)
    List<CimLotPriority> search(@Param("enabled") Boolean enabled,
                                @Param("kw") String keyword);
}
