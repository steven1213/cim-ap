package com.cim.mds.server.wiprule;

import java.util.List;

import com.cim.mds.server.edc.CimEdcParamSetRepository;
import com.cim.mds.server.inspection.CimInspectionStdRepository;
import com.cim.mds.server.site.EditLockDefData;
import com.cim.mds.server.site.EditLockSupport;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 抽检计划管理——检验/量测触发口径 CRUD（V41，GAP-08）。
 *
 * <p>守门：plan_code 全局唯一建后不可改；level/frequency_type/pick_rule 枚举校验；
 * EVERY_N_LOTS/BY_INTERVAL 必须配 frequency_value 且 &gt;0（BY_EQUIP 可空=每机每批）；
 * RANDOM/FIRST_LAST/BY_SLOT 必须配 pick_value 且 &gt;0（FIXED 可空）；绑定的
 * inspection_std / edc_param_set 必须存在（可空）。执行计数与触发归 MES。</p>
 */
@Service
@RequiredArgsConstructor
public class SamplingPlanAdminService {

    private final CimSamplingPlanRepository repository;
    private final CimInspectionStdRepository inspectionStdRepository;
    private final CimEdcParamSetRepository edcParamSetRepository;

    // ------------------------------------------------------------------ 视图 / 请求

    public record SamplingPlanView(String id, String planCode, String planName, String level,
                                   String frequencyType, Integer frequencyValue,
                                   String pickRule, Integer pickValue,
                                   String inspectionStdId, String edcParamSetId,
                                   Boolean tightenOnFail, Boolean enabled,
                                   Boolean occupied, String occupiedBy) {
    }

    public record SamplingPlanReq(String planCode, String planName, String level,
                                  String frequencyType, Integer frequencyValue,
                                  String pickRule, Integer pickValue,
                                  String inspectionStdId, String edcParamSetId,
                                  Boolean tightenOnFail, Boolean enabled) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<SamplingPlanView> list(String keyword) {
        return repository.search(blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public SamplingPlanView create(SamplingPlanReq req) {
        requireText(req.planCode(), "planCode");
        requireText(req.planName(), "planName");
        String code = req.planCode().trim();
        if (repository.existsByPlanCodeAndDeletedFalse(code)) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.sampling.codeDuplicate", code);
        }
        validateFrequency(req);
        validatePick(req);
        requireRefs(req);
        CimSamplingPlan entity = new CimSamplingPlan();
        entity.setPlanCode(code);
        apply(entity, req);
        return toView(repository.save(entity));
    }

    @Transactional
    public SamplingPlanView update(String id, SamplingPlanReq req) {
        CimSamplingPlan entity = requireOne(id);
        requireText(req.planName(), "planName");
        validateFrequency(req);
        validatePick(req);
        requireRefs(req);
        assertNotLockedByOther(entity);
        apply(entity, req);
        clearLock(entity);
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        CimSamplingPlan entity = requireOne(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        repository.save(entity);
    }

    // ------------------------------------------------------------------ 内部

    private void apply(CimSamplingPlan entity, SamplingPlanReq req) {
        entity.setPlanName(req.planName().trim());
        entity.setLevel(req.level() == null || req.level().isBlank()
                ? CimSamplingPlan.LEVEL_LOT : req.level());
        entity.setFrequencyType(req.frequencyType() == null || req.frequencyType().isBlank()
                ? CimSamplingPlan.FREQ_EVERY_N_LOTS : req.frequencyType());
        entity.setFrequencyValue(req.frequencyValue());
        entity.setPickRule(req.pickRule() == null || req.pickRule().isBlank()
                ? CimSamplingPlan.PICK_FIXED : req.pickRule());
        entity.setPickValue(req.pickValue());
        entity.setInspectionStdId(trimToNull(req.inspectionStdId()));
        entity.setEdcParamSetId(trimToNull(req.edcParamSetId()));
        entity.setTightenOnFail(Boolean.TRUE.equals(req.tightenOnFail()));
        entity.setEnabled(req.enabled() == null || req.enabled());
    }

    private void validateFrequency(SamplingPlanReq req) {
        String type = req.frequencyType() == null || req.frequencyType().isBlank()
                ? CimSamplingPlan.FREQ_EVERY_N_LOTS : req.frequencyType();
        boolean needValue = !CimSamplingPlan.FREQ_BY_EQUIP.equals(type);
        if (needValue && (req.frequencyValue() == null || req.frequencyValue() <= 0)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.sampling.freqValueRequired");
        }
    }

    private void validatePick(SamplingPlanReq req) {
        String rule = req.pickRule() == null || req.pickRule().isBlank()
                ? CimSamplingPlan.PICK_FIXED : req.pickRule();
        boolean needValue = !CimSamplingPlan.PICK_FIXED.equals(rule);
        if (needValue && (req.pickValue() == null || req.pickValue() <= 0)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.sampling.pickValueRequired");
        }
    }

    private void requireRefs(SamplingPlanReq req) {
        requireRef(req.inspectionStdId(), inspectionStdRepository::existsById,
                "mds.biz.sampling.stdNotFound");
        requireRef(req.edcParamSetId(), edcParamSetRepository::existsById,
                "mds.biz.sampling.paramSetNotFound");
    }

    private void requireRef(String id, java.util.function.Predicate<String> exists, String key) {
        String v = trimToNull(id);
        if (v != null && !exists.test(v)) {
            throw BizException.of(BizCode.DATA_NOT_FOUND, key, v);
        }
    }

    private CimSamplingPlan requireOne(String id) {
        return repository.findById(id)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.sampling.notFound", id));
    }

    private SamplingPlanView toView(CimSamplingPlan p) {
        return new SamplingPlanView(p.getId(), p.getPlanCode(), p.getPlanName(), p.getLevel(),
                p.getFrequencyType(), p.getFrequencyValue(), p.getPickRule(), p.getPickValue(),
                p.getInspectionStdId(), p.getEdcParamSetId(), p.getTightenOnFail(),
                p.getEnabled(), p.getOccupied(), p.getOccupiedBy());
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
