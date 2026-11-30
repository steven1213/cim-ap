package com.cim.mds.server.consumable;

import java.util.List;

import com.cim.mds.server.site.EditLockDefData;
import com.cim.mds.server.site.EditLockSupport;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 物料别名管理——三套料号映射 CRUD（V42 评审 P2）。
 *
 * <p>守门：alias_type 固定枚举（ERP/VENDOR/INTERNAL）；耗材必须存在；
 * （耗材×类型×编码）三元唯一；alias_code 建后不可改（外部体系引用锚点，
 * 改码等于换料）。MES/ERP 反查走 list(aliasCode) 口径。</p>
 */
@Service
@RequiredArgsConstructor
public class MaterialAliasAdminService {

    private final CimMaterialAliasRepository repository;
    private final CimConsumableRepository consumableRepository;

    // ------------------------------------------------------------------ 视图 / 请求

    public record MaterialAliasView(String id, String consumableId, String consCode,
                                    String aliasType, String aliasCode,
                                    Boolean occupied, String occupiedBy) {
    }

    public record MaterialAliasReq(String consumableId, String aliasType, String aliasCode) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<MaterialAliasView> list(String consumableId, String aliasType, String keyword) {
        return repository.search(blankToNull(consumableId), blankToNull(aliasType),
                        blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public MaterialAliasView create(MaterialAliasReq req) {
        requireText(req.consumableId(), "consumableId");
        requireText(req.aliasCode(), "aliasCode");
        String type = requireType(req.aliasType());
        requireConsumable(req.consumableId());
        if (repository.existsByConsumableIdAndAliasTypeAndAliasCodeAndDeletedFalse(
                req.consumableId().trim(), type, req.aliasCode().trim())) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.alias.duplicate",
                    req.aliasCode().trim());
        }
        CimMaterialAlias entity = new CimMaterialAlias();
        entity.setConsumableId(req.consumableId().trim());
        entity.setAliasType(type);
        entity.setAliasCode(req.aliasCode().trim());
        return toView(repository.save(entity));
    }

    @Transactional
    public MaterialAliasView update(String id, MaterialAliasReq req) {
        CimMaterialAlias entity = requireOne(id);
        requireText(req.aliasCode(), "aliasCode");
        String type = requireType(req.aliasType());
        requireConsumable(req.consumableId());
        // alias_code 建后不可改（外部体系引用锚点）；类型/耗材可改但三元判重
        boolean dimensionChanged = !entity.getConsumableId().equals(req.consumableId().trim())
                || !entity.getAliasType().equals(type)
                || !entity.getAliasCode().equals(req.aliasCode().trim());
        if (dimensionChanged && repository
                .existsByConsumableIdAndAliasTypeAndAliasCodeAndDeletedFalse(
                        req.consumableId().trim(), type, req.aliasCode().trim())) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.alias.duplicate",
                    req.aliasCode().trim());
        }
        assertNotLockedByOther(entity);
        entity.setConsumableId(req.consumableId().trim());
        entity.setAliasType(type);
        entity.setAliasCode(req.aliasCode().trim());
        clearLock(entity);
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        CimMaterialAlias entity = requireOne(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        repository.save(entity);
    }

    // ------------------------------------------------------------------ 内部

    private String requireType(String type) {
        if (!List.of(CimMaterialAlias.TYPE_ERP, CimMaterialAlias.TYPE_VENDOR,
                CimMaterialAlias.TYPE_INTERNAL).contains(type)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.alias.typeInvalid", type);
        }
        return type;
    }

    private void requireConsumable(String consumableId) {
        consumableRepository.findById(consumableId.trim())
                .filter(c -> !Boolean.TRUE.equals(c.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.alias.consumableNotFound", consumableId));
    }

    private CimMaterialAlias requireOne(String id) {
        return repository.findById(id)
                .filter(a -> !Boolean.TRUE.equals(a.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.alias.notFound", id));
    }

    private MaterialAliasView toView(CimMaterialAlias a) {
        String consCode = consumableRepository.findById(a.getConsumableId())
                .map(CimConsumable::getConsCode).orElse(null);
        return new MaterialAliasView(a.getId(), a.getConsumableId(), consCode,
                a.getAliasType(), a.getAliasCode(), a.getOccupied(), a.getOccupiedBy());
    }

    private static void assertNotLockedByOther(EditLockDefData entity) {
        if (Boolean.TRUE.equals(entity.getOccupied())
                && entity.getOccupiedBy() != null
                && !entity.getOccupiedBy().equals(EditLockSupport.currentUser())) {
            throw new BizException(BizCode.OPERATION_NOT_ALLOWED,
                    "该记录正在被 " + entity.getOccupiedBy() + " 编辑，暂不能修改或删除");
        }
    }

    private static void clearLock(EditLockDefData entity) {
        entity.setOccupied(Boolean.FALSE);
        entity.setOccupiedBy(null);
        entity.setOccupiedAt(null);
    }

    private static void requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.common.fieldRequired", field);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
