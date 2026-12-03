package com.cim.mes.server.order.interfaces.erp;

import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * ERP 编码映射行——防腐层维护的数据，不进领域主表。
 *
 * <p>增加一套 ERP 时只加映射数据与必要的翻译分支，不改订单领域模型。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_erp_code_mapping", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_erp_mapping_key",
                columnNames = {"external_system", "mapping_type", "external_code", "site_code", "deleted"})
})
public class ErpCodeMapping extends BaseDefData {

    @Enumerated(EnumType.STRING)
    @Column(name = "mapping_type", length = 32, nullable = false)
    private MappingType mappingType;

    @Column(name = "external_system", length = 64, nullable = false)
    private String externalSystem;

    @Column(name = "external_code", length = 128, nullable = false)
    private String externalCode;

    @Column(name = "internal_code", length = 128, nullable = false)
    private String internalCode;

    /** 站点范围；空表示全 Site 通用。 */
    @Column(name = "site_code", length = 64)
    private String siteCode;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;

    @Column(name = "valid_from")
    private LocalDateTime validFrom;

    @Column(name = "valid_to")
    private LocalDateTime validTo;
}
