package com.cim.mes.server.projection;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 执行态投影仓储。查询一律下推到 SQL（不在应用层全表捞完再 filter）。 */
public interface MesMdProjectionRepository extends JpaRepository<MesMdProjection, String> {

    Optional<MesMdProjection> findByDomainAndEntityIdAndDeletedFalse(String domain, String entityId);

    /** 工单发工前校验：指定 Flow 编码必须是 ACTIVE 投影（不跨库查 MDS）。 */
    Optional<MesMdProjection> findFirstByDomainAndEntityCodeAndStateAndDeletedFalse(
            String domain, String entityCode, String state);

    /** 派工热路径：按域 + 站点取生效投影（本库查询，不跨 AP）。 */
    @Query("""
            select p from MesMdProjection p
             where p.deleted = false
               and p.domain = :domain
               and (:siteCode is null or p.siteCode = :siteCode)
               and (:state is null or p.state = :state)
             order by p.entityCode asc
            """)
    List<MesMdProjection> lookup(@Param("domain") String domain,
            @Param("siteCode") String siteCode,
            @Param("state") String state);
}
