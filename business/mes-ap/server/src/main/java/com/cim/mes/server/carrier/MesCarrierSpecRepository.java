package com.cim.mes.server.carrier;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 载具规格投影仓储。查询一律下推到 SQL（不在应用层全表捞完再 filter）。 */
public interface MesCarrierSpecRepository extends JpaRepository<MesCarrierSpec, String> {

    /** 幂等键：按 spec_code 取当前投影行。 */
    Optional<MesCarrierSpec> findBySpecCodeAndDeletedFalse(String specCode);

    /** 批量创建选型：state 过滤下推（ACTIVE 才可选）。 */
    @Query("""
            select s from MesCarrierSpec s
             where s.deleted = false
               and (:state is null or s.state = :state)
               and (:kw is null
                    or lower(s.specCode) like lower(concat('%', :kw, '%'))
                    or lower(s.specName) like lower(concat('%', :kw, '%')))
             order by s.specCode asc
            """)
    List<MesCarrierSpec> search(@Param("state") String state,
                                @Param("kw") String keyword);
}
