package com.cim.mds.server.wiprule;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.cim.mds.server.site.EditLockDefData;
import com.cim.mds.server.site.EditLockSupport;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Hold 类型管理——类型/作用范围/放行条件矩阵 CRUD（V40，GAP-05）。
 *
 * <p>守门：type_key 只能取七类固定枚举且全局唯一、建后不可改（MES 按键引用）；
 * scope 每个逗号段必须是四级枚举；放行角色集只存角色 code 逗号串（角色合法性
 * 由 MES 运行时对照 IAM 判定，MDS 不做硬校验）。</p>
 */
@Service
@RequiredArgsConstructor
public class HoldTypeAdminService {

    /** 七类固定语义键（建后不可改）。 */
    public static final Set<String> TYPE_KEYS = Set.of(
            "MAN", "AUTO", "FUTURE", "ENG", "QUAL", "CUST", "LOAN");

    /** 作用范围四级枚举。 */
    public static final Set<String> SCOPES = Set.of("LOT", "WAFER", "CARRIER", "EQUIP");

    private final CimHoldTypeRepository repository;

    // ------------------------------------------------------------------ 视图 / 请求

    public record HoldTypeView(String id, String typeKey, String typeName,
                               String scope, String releaseRoles,
                               Boolean requiresMrb, Boolean requiresOcapClosed,
                               Integer sortNo, Boolean enabled,
                               Boolean occupied, String occupiedBy) {
    }

    public record HoldTypeReq(String typeKey, String typeName, String scope, String releaseRoles,
                              Boolean requiresMrb, Boolean requiresOcapClosed,
                              Integer sortNo, Boolean enabled) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<HoldTypeView> list(String keyword) {
        return repository.search(null, blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public HoldTypeView create(HoldTypeReq req) {
        requireText(req.typeKey(), "typeKey");
        requireText(req.typeName(), "typeName");
        String key = req.typeKey().trim();
        if (!TYPE_KEYS.contains(key)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.holdType.keyInvalid", key);
        }
        // 参数校验优先于撞键判定（枚举键可能已被种子占用，坏 scope 不应被 409 掩盖）
        String scope = validateScope(req.scope());
        if (repository.existsByTypeKeyAndDeletedFalse(key)) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.holdType.keyDuplicate", key);
        }
        CimHoldType entity = new CimHoldType();
        entity.setTypeKey(key);
        apply(entity, req, scope);
        return toView(repository.save(entity));
    }

    @Transactional
    public HoldTypeView update(String id, HoldTypeReq req) {
        CimHoldType entity = requireOne(id);
        requireText(req.typeName(), "typeName");
        String scope = validateScope(req.scope());
        assertNotLockedByOther(entity);
        apply(entity, req, scope);
        clearLock(entity);
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        CimHoldType entity = requireOne(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        repository.save(entity);
    }

    // ------------------------------------------------------------------ 内部

    private void apply(CimHoldType entity, HoldTypeReq req, String scope) {
        entity.setTypeName(req.typeName().trim());
        entity.setScope(scope);
        entity.setReleaseRoles(trimToNull(req.releaseRoles()));
        entity.setRequiresMrb(Boolean.TRUE.equals(req.requiresMrb()));
        entity.setRequiresOcapClosed(Boolean.TRUE.equals(req.requiresOcapClosed()));
        entity.setSortNo(req.sortNo() == null ? Integer.valueOf(100) : req.sortNo());
        entity.setEnabled(req.enabled() == null || req.enabled());
    }

    /** scope 必填，逗号分隔多段且每段必须是四级枚举；返回去重归一化值。 */
    private String validateScope(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.holdType.scopeRequired");
        }
        Set<String> picked = new LinkedHashSet<>();
        for (String seg : raw.split(",")) {
            String s = seg.trim();
            if (s.isEmpty()) {
                continue;
            }
            if (!SCOPES.contains(s)) {
                throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.holdType.scopeInvalid", s);
            }
            picked.add(s);
        }
        if (picked.isEmpty()) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.holdType.scopeRequired");
        }
        return String.join(",", picked);
    }

    private CimHoldType requireOne(String id) {
        return repository.findById(id)
                .filter(h -> !Boolean.TRUE.equals(h.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.holdType.notFound", id));
    }

    private HoldTypeView toView(CimHoldType h) {
        return new HoldTypeView(h.getId(), h.getTypeKey(), h.getTypeName(), h.getScope(),
                h.getReleaseRoles(), h.getRequiresMrb(), h.getRequiresOcapClosed(),
                h.getSortNo(), h.getEnabled(), h.getOccupied(), h.getOccupiedBy());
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

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
