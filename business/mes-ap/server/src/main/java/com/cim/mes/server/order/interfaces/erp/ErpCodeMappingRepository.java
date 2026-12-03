package com.cim.mes.server.order.interfaces.erp;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 编码映射仓储（翻译时查表，维护页在 P2）。 */
public interface ErpCodeMappingRepository extends JpaRepository<ErpCodeMapping, String> {

    List<ErpCodeMapping> findAllByExternalSystemAndMappingTypeAndExternalCodeAndEnabledTrueAndDeletedFalse(
            String externalSystem, MappingType mappingType, String externalCode);

    List<ErpCodeMapping> findByDeletedFalseOrderByCreateTimeDesc();

    List<ErpCodeMapping> findByExternalSystemAndDeletedFalseOrderByCreateTimeDesc(String externalSystem);
}
