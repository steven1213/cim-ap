package com.cim.mds.server.wiprule;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import com.cim.mds.server.equipment.CimEquipmentRepository;
import com.cim.mds.server.site.EditLockDefData;
import com.cim.mds.server.site.EditLockSupport;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 设备资格矩阵管理——机台时效性许可 CRUD + 运行时资格判定（V41）。
 *
 * <p>守门：设备必须存在；(from, to) 成对且 from &lt; to；状态/过期动作枚举校验；
 * 维度（设备×配方×产品）判重（recipe/product 可空，应用层守门——唯一索引对
 * NULL 不生效）。check 运行时判定：SUSPENDED &gt; EXPIRED &gt; QUALIFIED，
 * 多条命中取最严处置（LOCK &gt; WARN）；无任何命中资格 = NOT_CONFIGURED
 * （静态能力由 capability 管，qual 缺配不拦截）。</p>
 */
@Service
@RequiredArgsConstructor
public class EquipmentQualAdminService {

    private final CimEquipmentQualRepository repository;
    private final CimEquipmentRepository equipmentRepository;

    // ------------------------------------------------------------------ 视图 / 请求

    public record EquipmentQualView(String id, String equipmentId, String recipeRef,
                                    String productId, String qualState,
                                    LocalDateTime effectiveFrom, LocalDateTime effectiveTo,
                                    String expireAction, Boolean enabled,
                                    Boolean occupied, String occupiedBy) {
    }

    public record EquipmentQualReq(String equipmentId, String recipeRef, String productId,
                                   String qualState, LocalDateTime effectiveFrom,
                                   LocalDateTime effectiveTo, String expireAction,
                                   Boolean enabled) {
    }

    /** 运行时资格判定结果（MES 开批/派工前调用）。 */
    public record QualCheckView(String equipmentId, String recipeRef, String productId,
                                String state, String action, String qualId,
                                LocalDateTime effectiveTo) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<EquipmentQualView> list(String equipmentId, String keyword) {
        return repository.search(blankToNull(equipmentId), blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    /**
     * 运行时资格判定（只读，now() 实时计算，不改库）。
     * 命中口径：资格的 recipe_ref/product_id 为空 = 通配；非空须精确匹配。
     */
    @Transactional(readOnly = true)
    public QualCheckView check(String equipmentId, String recipeRef, String productId) {
        String recipe = trimToNull(recipeRef);
        String product = trimToNull(productId);
        List<CimEquipmentQual> matched = repository
                .findAllByEquipmentIdAndDeletedFalseAndEnabledTrue(equipmentId).stream()
                .filter(q -> q.getRecipeRef() == null || q.getRecipeRef().equals(recipe))
                .filter(q -> q.getProductId() == null || q.getProductId().equals(product))
                .toList();
        if (matched.isEmpty()) {
            return new QualCheckView(equipmentId, recipe, product, "NOT_CONFIGURED", "NONE",
                    null, null);
        }
        LocalDateTime now = LocalDateTime.now();
        // 最严优先：SUSPENDED > EXPIRED > QUALIFIED；同档取处置更严（LOCK > WARN）的
        Comparator<CimEquipmentQual> severity = Comparator
                .comparingInt((CimEquipmentQual q) -> rankState(q, now))
                .thenComparingInt(q -> "LOCK".equals(q.getExpireAction()) ? 0 : 1);
        CimEquipmentQual worst = matched.stream().min(severity).orElseThrow();
        return new QualCheckView(equipmentId, recipe, product,
                runtimeState(worst, now), runtimeAction(worst, now),
                worst.getId(), worst.getEffectiveTo());
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public EquipmentQualView create(EquipmentQualReq req) {
        requireText(req.equipmentId(), "equipmentId");
        requireTimePair(req.effectiveFrom(), req.effectiveTo());
        String state = validateState(req.qualState());
        String action = validateAction(req.expireAction());
        requireEquipment(req.equipmentId());
        String recipe = trimToNull(req.recipeRef());
        String product = trimToNull(req.productId());
        if (repository.countDimension(req.equipmentId().trim(), recipe, product) > 0) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.equipQual.dimensionDuplicate");
        }
        CimEquipmentQual entity = new CimEquipmentQual();
        entity.setEquipmentId(req.equipmentId().trim());
        entity.setRecipeRef(recipe);
        entity.setProductId(product);
        apply(entity, req, state, action);
        return toView(repository.save(entity));
    }

    @Transactional
    public EquipmentQualView update(String id, EquipmentQualReq req) {
        CimEquipmentQual entity = requireOne(id);
        requireText(req.equipmentId(), "equipmentId");
        requireTimePair(req.effectiveFrom(), req.effectiveTo());
        String state = validateState(req.qualState());
        String action = validateAction(req.expireAction());
        requireEquipment(req.equipmentId());
        String recipe = trimToNull(req.recipeRef());
        String product = trimToNull(req.productId());
        boolean dimensionChanged = !entity.getEquipmentId().equals(req.equipmentId().trim())
                || !java.util.Objects.equals(entity.getRecipeRef(), recipe)
                || !java.util.Objects.equals(entity.getProductId(), product);
        if (dimensionChanged
                && repository.countDimension(req.equipmentId().trim(), recipe, product) > 0) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.equipQual.dimensionDuplicate");
        }
        assertNotLockedByOther(entity);
        entity.setEquipmentId(req.equipmentId().trim());
        entity.setRecipeRef(recipe);
        entity.setProductId(product);
        apply(entity, req, state, action);
        clearLock(entity);
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        CimEquipmentQual entity = requireOne(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        repository.save(entity);
    }

    // ------------------------------------------------------------------ 内部

    private void apply(CimEquipmentQual entity, EquipmentQualReq req,
                       String state, String action) {
        entity.setQualState(state);
        entity.setEffectiveFrom(req.effectiveFrom());
        entity.setEffectiveTo(req.effectiveTo());
        entity.setExpireAction(action);
        entity.setEnabled(req.enabled() == null || req.enabled());
    }

    private int rankState(CimEquipmentQual q, LocalDateTime now) {
        if (CimEquipmentQual.STATE_SUSPENDED.equals(q.getQualState())) {
            return 0;
        }
        if (now.isAfter(q.getEffectiveTo()) || now.isBefore(q.getEffectiveFrom())) {
            return 1;
        }
        return 2;
    }

    private String runtimeState(CimEquipmentQual q, LocalDateTime now) {
        return switch (rankState(q, now)) {
            case 0 -> CimEquipmentQual.STATE_SUSPENDED;
            case 1 -> CimEquipmentQual.STATE_EXPIRED;
            default -> CimEquipmentQual.STATE_QUALIFIED;
        };
    }

    private String runtimeAction(CimEquipmentQual q, LocalDateTime now) {
        return rankState(q, now) == 1 ? q.getExpireAction() : "NONE";
    }

    private void requireEquipment(String equipmentId) {
        equipmentRepository.findById(equipmentId.trim())
                .filter(e -> !Boolean.TRUE.equals(e.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.equipQual.equipmentNotFound", equipmentId));
    }

    private void requireTimePair(LocalDateTime from, LocalDateTime to) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.equipQual.timePair");
        }
    }

    private String validateState(String state) {
        if (state == null || state.isBlank()) {
            return CimEquipmentQual.STATE_QUALIFIED;
        }
        if (!List.of(CimEquipmentQual.STATE_QUALIFIED, CimEquipmentQual.STATE_EXPIRED,
                CimEquipmentQual.STATE_SUSPENDED).contains(state)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.equipQual.stateInvalid", state);
        }
        return state;
    }

    private String validateAction(String action) {
        if (action == null || action.isBlank()) {
            return CimEquipmentQual.ACTION_LOCK;
        }
        if (!List.of(CimEquipmentQual.ACTION_LOCK, CimEquipmentQual.ACTION_WARN)
                .contains(action)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.equipQual.actionInvalid",
                    action);
        }
        return action;
    }

    private CimEquipmentQual requireOne(String id) {
        return repository.findById(id)
                .filter(q -> !Boolean.TRUE.equals(q.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.equipQual.notFound", id));
    }

    private EquipmentQualView toView(CimEquipmentQual q) {
        return new EquipmentQualView(q.getId(), q.getEquipmentId(), q.getRecipeRef(),
                q.getProductId(), q.getQualState(), q.getEffectiveFrom(), q.getEffectiveTo(),
                q.getExpireAction(), q.getEnabled(), q.getOccupied(), q.getOccupiedBy());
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
