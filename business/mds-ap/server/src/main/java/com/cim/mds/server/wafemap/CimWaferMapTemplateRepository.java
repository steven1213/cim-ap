package com.cim.mds.server.wafemap;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Wafer Map 模板（V44）仓储。 */
public interface CimWaferMapTemplateRepository extends JpaRepository<CimWaferMapTemplate, String> {

    boolean existsByTemplateCodeAndDeletedFalse(String templateCode);

    /** 列表：按晶圆尺寸过滤（可空）+ 关键字（编码/名称模糊）。 */
    @Query("""
            select t from CimWaferMapTemplate t
             where t.deleted = false
               and (:waferSize is null or t.waferSize = :waferSize)
               and (:kw is null
                    or lower(t.templateCode) like lower(concat('%', :kw, '%'))
                    or lower(t.templateName) like lower(concat('%', :kw, '%')))
             order by t.templateCode asc
            """)
    List<CimWaferMapTemplate> search(@Param("waferSize") String waferSize,
                                     @Param("kw") String keyword);
}
