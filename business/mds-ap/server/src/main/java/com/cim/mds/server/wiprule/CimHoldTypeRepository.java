package com.cim.mds.server.wiprule;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Hold 类型仓储。 */
public interface CimHoldTypeRepository extends JpaRepository<CimHoldType, String> {

    Optional<CimHoldType> findByTypeKeyAndDeletedFalse(String typeKey);

    boolean existsByTypeKeyAndDeletedFalse(String typeKey);

    /**
     * 列表：启用过滤（可空=全量）+ 关键字（键/名称模糊）。
     * 排序：sort_no 升序。
     */
    @Query("""
            select h from CimHoldType h
             where h.deleted = false
               and (:enabled is null or h.enabled = :enabled)
               and (:kw is null
                    or lower(h.typeKey) like lower(concat('%', :kw, '%'))
                    or lower(h.typeName) like lower(concat('%', :kw, '%')))
             order by h.sortNo asc, h.typeKey asc
            """)
    List<CimHoldType> search(@Param("enabled") Boolean enabled,
                             @Param("kw") String keyword);
}
