package com.cim.mds.server.consumable;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 物料别名仓储。 */
public interface CimMaterialAliasRepository extends JpaRepository<CimMaterialAlias, String> {

    boolean existsByConsumableIdAndAliasTypeAndAliasCodeAndDeletedFalse(
            String consumableId, String aliasType, String aliasCode);

    /** 别名编码反查（MES/ERP 对接口径：alias_code 唯一定位到耗材）。 */
    List<CimMaterialAlias> findAllByAliasCodeAndDeletedFalse(String aliasCode);

    List<CimMaterialAlias> findByConsumableIdAndDeletedFalse(String consumableId);

    /**
     * 列表：耗材过滤（可空）+ 类型过滤（可空）+ 关键字（别名编码模糊）。
     * 排序：耗材、类型、编码。
     */
    @Query("""
            select a from CimMaterialAlias a
             where a.deleted = false
               and (:cons is null or a.consumableId = :cons)
               and (:type is null or a.aliasType = :type)
               and (:kw is null or lower(a.aliasCode) like lower(concat('%', :kw, '%')))
             order by a.consumableId asc, a.aliasType asc, a.aliasCode asc
            """)
    List<CimMaterialAlias> search(@Param("cons") String consumableId,
                                  @Param("type") String aliasType,
                                  @Param("kw") String keyword);
}
