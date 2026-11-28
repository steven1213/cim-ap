package com.cim.mds.server.wiprule;

import java.math.BigDecimal;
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
 * 派工优先级等级管理——开批等级字典 + 自动升级规则 CRUD（V40，GAP-01）。
 *
 * <p>守门：priority_code 全局唯一建后不可改；score 必填；is_default 全局唯一
 * （置默认时自动清其它默认）；升级链成对配置且目标必须存在、分值更高、不可指向自身。
 * MES 按编码字符串引用，删除不做反向引用守门。</p>
 */
@Service
@RequiredArgsConstructor
public class LotPriorityAdminService {

    private final CimLotPriorityRepository repository;

    // ------------------------------------------------------------------ 视图 / 请求

    public record LotPriorityView(String id, String priorityCode, String priorityName,
                                  Integer score, Boolean defaultFlag,
                                  BigDecimal escalateAfterHours, String escalateToCode,
                                  Boolean enabled, Boolean occupied, String occupiedBy) {
    }

    public record LotPriorityReq(String priorityCode, String priorityName, Integer score,
                                 Boolean defaultFlag, BigDecimal escalateAfterHours,
                                 String escalateToCode, Boolean enabled) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<LotPriorityView> list(String keyword) {
        return repository.search(null, blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public LotPriorityView create(LotPriorityReq req) {
        requireText(req.priorityCode(), "priorityCode");
        requireText(req.priorityName(), "priorityName");
        requireScore(req.score());
        String code = req.priorityCode().trim();
        if (repository.existsByPriorityCodeAndDeletedFalse(code)) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.lotp.codeDuplicate", code);
        }
        validateEscalate(code, req);
        CimLotPriority entity = new CimLotPriority();
        entity.setPriorityCode(code);
        apply(entity, req);
        if (Boolean.TRUE.equals(entity.getDefaultFlag())) {
            clearOtherDefaults(null);
        }
        return toView(repository.save(entity));
    }

    @Transactional
    public LotPriorityView update(String id, LotPriorityReq req) {
        CimLotPriority entity = requireOne(id);
        requireText(req.priorityName(), "priorityName");
        requireScore(req.score());
        validateEscalate(entity.getPriorityCode(), req);
        assertNotLockedByOther(entity);
        apply(entity, req);
        if (Boolean.TRUE.equals(entity.getDefaultFlag())) {
            clearOtherDefaults(entity.getId());
        }
        clearLock(entity);
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        CimLotPriority entity = requireOne(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        repository.save(entity);
    }

    // ------------------------------------------------------------------ 内部

    private void apply(CimLotPriority entity, LotPriorityReq req) {
        entity.setPriorityName(req.priorityName().trim());
        entity.setScore(req.score());
        entity.setDefaultFlag(Boolean.TRUE.equals(req.defaultFlag()));
        entity.setEscalateAfterHours(req.escalateAfterHours());
        entity.setEscalateToCode(trimToNull(req.escalateToCode()));
        entity.setEnabled(req.enabled() == null || req.enabled());
    }

    private void requireScore(Integer score) {
        if (score == null) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.lotp.scoreRequired");
        }
    }

    /** 升级链成对 + 目标存在 + 分值更高 + 不可指向自身。 */
    private void validateEscalate(String selfCode, LotPriorityReq req) {
        boolean hasHours = req.escalateAfterHours() != null
                && req.escalateAfterHours().compareTo(BigDecimal.ZERO) > 0;
        String to = trimToNull(req.escalateToCode());
        if (!hasHours && to == null) {
            return;
        }
        if (hasHours != (to != null)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.lotp.escalatePair");
        }
        if (to.equals(selfCode)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.lotp.escalateSelf");
        }
        CimLotPriority target = repository.findByPriorityCodeAndDeletedFalse(to)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.lotp.escalateTargetNotFound", to));
        if (req.score() != null
                && target.getScore() != null
                && target.getScore() <= req.score()) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.lotp.escalateTargetScore",
                    to, String.valueOf(target.getScore()));
        }
    }

    private void clearOtherDefaults(String excludeId) {
        repository.findAllByDefaultFlagTrueAndDeletedFalse().stream()
                .filter(p -> !p.getId().equals(excludeId))
                .forEach(p -> {
                    p.setDefaultFlag(Boolean.FALSE);
                    repository.save(p);
                });
    }

    private CimLotPriority requireOne(String id) {
        return repository.findById(id)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.lotp.notFound", id));
    }

    private LotPriorityView toView(CimLotPriority p) {
        return new LotPriorityView(p.getId(), p.getPriorityCode(), p.getPriorityName(),
                p.getScore(), p.getDefaultFlag(), p.getEscalateAfterHours(),
                p.getEscalateToCode(), p.getEnabled(), p.getOccupied(), p.getOccupiedBy());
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
