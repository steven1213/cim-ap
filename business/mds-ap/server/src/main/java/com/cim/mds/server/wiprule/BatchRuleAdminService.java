package com.cim.mds.server.wiprule;

import java.util.List;
import java.util.Set;

import com.cim.mds.server.site.CimProduct;
import com.cim.mds.server.site.CimProductRepository;
import com.cim.mds.server.site.EditLockDefData;
import com.cim.mds.server.site.EditLockSupport;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 合批对齐规则管理——产品维规则 CRUD（V40，GAP-03）。
 *
 * <p>守门：rule_code 全局唯一建后不可改；一个产品一条规则（重复即拒）；
 * 产品必须真实存在；align_mode 只取两枚举；tailend_min_qty ≥ 0。</p>
 */
@Service
@RequiredArgsConstructor
public class BatchRuleAdminService {

    /** 对齐口径枚举。 */
    public static final Set<String> ALIGN_MODES = Set.of("SAME_NODE", "SAME_STEP_TYPE");

    private final CimBatchRuleRepository repository;
    private final CimProductRepository productRepository;

    // ------------------------------------------------------------------ 视图 / 请求

    public record BatchRuleView(String id, String ruleCode, String productId,
                                String productCode, String productName,
                                String alignMode, Boolean keepQtyBalance,
                                Integer tailendMinQty, Boolean enabled,
                                Boolean occupied, String occupiedBy) {
    }

    public record BatchRuleReq(String ruleCode, String productId, String alignMode,
                               Boolean keepQtyBalance, Integer tailendMinQty,
                               Boolean enabled) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<BatchRuleView> list(String productId, String keyword) {
        return repository.search(null, blankToNull(productId), blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public BatchRuleView create(BatchRuleReq req) {
        requireText(req.ruleCode(), "ruleCode");
        requireText(req.productId(), "productId");
        String code = req.ruleCode().trim();
        if (repository.existsByRuleCodeAndDeletedFalse(code)) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.batchRule.codeDuplicate", code);
        }
        requireProduct(req.productId());
        if (repository.existsByProductIdAndDeletedFalse(req.productId())) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.batchRule.productDuplicate");
        }
        String alignMode = validateAlignMode(req.alignMode());
        validateTailend(req.tailendMinQty());
        CimBatchRule entity = new CimBatchRule();
        entity.setRuleCode(code);
        apply(entity, req, alignMode);
        return toView(repository.save(entity));
    }

    @Transactional
    public BatchRuleView update(String id, BatchRuleReq req) {
        CimBatchRule entity = requireOne(id);
        requireText(req.productId(), "productId");
        requireProduct(req.productId());
        if (!entity.getProductId().equals(req.productId())
                && repository.existsByProductIdAndDeletedFalse(req.productId())) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.batchRule.productDuplicate");
        }
        String alignMode = validateAlignMode(req.alignMode());
        validateTailend(req.tailendMinQty());
        assertNotLockedByOther(entity);
        apply(entity, req, alignMode);
        clearLock(entity);
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        CimBatchRule entity = requireOne(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        repository.save(entity);
    }

    // ------------------------------------------------------------------ 内部

    private void apply(CimBatchRule entity, BatchRuleReq req, String alignMode) {
        entity.setProductId(req.productId());
        entity.setAlignMode(alignMode);
        entity.setKeepQtyBalance(req.keepQtyBalance() == null || req.keepQtyBalance());
        entity.setTailendMinQty(req.tailendMinQty());
        entity.setEnabled(req.enabled() == null || req.enabled());
    }

    private String validateAlignMode(String raw) {
        String v = raw == null ? "SAME_NODE" : raw.trim();
        if (!ALIGN_MODES.contains(v)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.batchRule.alignInvalid", v);
        }
        return v;
    }

    private void validateTailend(Integer qty) {
        if (qty != null && qty < 0) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.batchRule.tailendInvalid");
        }
    }

    private void requireProduct(String productId) {
        if (productRepository.findById(productId)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted())).isEmpty()) {
            throw BizException.of(BizCode.DATA_NOT_FOUND,
                    "mds.biz.batchRule.productNotFound", productId);
        }
    }

    private CimBatchRule requireOne(String id) {
        return repository.findById(id)
                .filter(b -> !Boolean.TRUE.equals(b.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.batchRule.notFound", id));
    }

    private BatchRuleView toView(CimBatchRule b) {
        CimProduct product = productRepository.findById(b.getProductId()).orElse(null);
        return new BatchRuleView(b.getId(), b.getRuleCode(), b.getProductId(),
                product == null ? null : product.getProductCode(),
                product == null ? null : product.getProductName(),
                b.getAlignMode(), b.getKeepQtyBalance(), b.getTailendMinQty(),
                b.getEnabled(), b.getOccupied(), b.getOccupiedBy());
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
