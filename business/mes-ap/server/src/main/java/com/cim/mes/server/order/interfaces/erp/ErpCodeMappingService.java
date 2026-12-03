package com.cim.mes.server.order.interfaces.erp;

import java.time.LocalDateTime;
import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ERP 编码映射维护（防腐层字典）。
 *
 * <p>新增一套 ERP 只需加映射数据，不改订单领域模型。更新走「查实体 → 拷字段」，
 * 不接收前端裸实体（避免主键/审计字段被覆盖）。</p>
 */
@Service
@RequiredArgsConstructor
public class ErpCodeMappingService {

    private final ErpCodeMappingRepository repository;
    private final IdGenerator idGenerator;

    public record MappingInput(MappingType mappingType, String externalSystem, String externalCode,
                               String internalCode, String siteCode, Boolean enabled,
                               LocalDateTime validFrom, LocalDateTime validTo) {
    }

    @Transactional(readOnly = true)
    public List<ErpCodeMapping> list(String externalSystem) {
        return externalSystem == null || externalSystem.isBlank()
                ? repository.findByDeletedFalseOrderByCreateTimeDesc()
                : repository.findByExternalSystemAndDeletedFalseOrderByCreateTimeDesc(externalSystem);
    }

    @Transactional
    public ErpCodeMapping create(MappingInput in) {
        ErpCodeMapping row = new ErpCodeMapping();
        row.setId(idGenerator.nextId());
        copy(in, row);
        return repository.save(row);
    }

    @Transactional
    public ErpCodeMapping update(String id, MappingInput in) {
        ErpCodeMapping row = require(id);
        copy(in, row);
        return repository.save(row);
    }

    /** 逻辑删除：唯一键含 deleted，重开同键不会冲突。 */
    @Transactional
    public void delete(String id) {
        ErpCodeMapping row = require(id);
        row.setDeleted(Boolean.TRUE);
        repository.save(row);
    }

    private ErpCodeMapping require(String id) {
        return repository.findById(id)
                .filter(r -> !Boolean.TRUE.equals(r.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND, "mes.biz.acl.mappingNotFound", id));
    }

    private static void copy(MappingInput in, ErpCodeMapping row) {
        if (in.mappingType() == null || in.externalSystem() == null || in.externalSystem().isBlank()
                || in.externalCode() == null || in.externalCode().isBlank()
                || in.internalCode() == null || in.internalCode().isBlank()) {
            throw BizException.paramInvalid("mappingType/externalSystem/externalCode/internalCode");
        }
        row.setMappingType(in.mappingType());
        row.setExternalSystem(in.externalSystem());
        row.setExternalCode(in.externalCode());
        row.setInternalCode(in.internalCode());
        row.setSiteCode(in.siteCode() == null || in.siteCode().isBlank() ? null : in.siteCode());
        row.setEnabled(in.enabled() == null ? Boolean.TRUE : in.enabled());
        row.setValidFrom(in.validFrom());
        row.setValidTo(in.validTo());
    }
}
