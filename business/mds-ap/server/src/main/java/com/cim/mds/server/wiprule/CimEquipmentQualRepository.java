package com.cim.mds.server.wiprule;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 设备资格矩阵仓储。 */
public interface CimEquipmentQualRepository extends JpaRepository<CimEquipmentQual, String> {

    Optional<CimEquipmentQual> findByEquipmentIdAndRecipeRefAndProductIdAndDeletedFalse(
            String equipmentId, String recipeRef, String productId);

    /** 维度判重（recipe_ref/product_id 可空）：null 只与 null 冲突（通配维度互斥），非空精确相等。 */
    @Query("""
            select count(q) from CimEquipmentQual q
             where q.deleted = false
               and q.equipmentId = :eqp
               and ((:recipeRef is null and q.recipeRef is null)
                    or (:recipeRef is not null and q.recipeRef = :recipeRef))
               and ((:productId is null and q.productId is null)
                    or (:productId is not null and q.productId = :productId))
            """)
    long countDimension(@Param("eqp") String equipmentId,
                        @Param("recipeRef") String recipeRef,
                        @Param("productId") String productId);

    /** 设备维度资格列表（check 运行时判定的候选集）。 */
    List<CimEquipmentQual> findAllByEquipmentIdAndDeletedFalseAndEnabledTrue(String equipmentId);

    /**
     * 列表：设备过滤（可空）+ 关键字（recipe_ref 模糊）。
     * 排序：设备、生效止倒序（即将过期的排前面，直观回显）。
     */
    @Query("""
            select q from CimEquipmentQual q
             where q.deleted = false
               and (:eqp is null or q.equipmentId = :eqp)
               and (:kw is null or lower(q.recipeRef) like lower(concat('%', :kw, '%')))
             order by q.equipmentId asc, q.effectiveTo desc
            """)
    List<CimEquipmentQual> search(@Param("eqp") String equipmentId,
                                  @Param("kw") String keyword);
}
