package com.cim.mds.server.site;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.cim.mds.server.namingrule.NamingRuleAdminService;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;
import com.cim.system.dict.SysDictService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.cim.mds.server.editlock.EditLockDefData;
import com.cim.mds.server.editlock.EditLockSupport;
import com.cim.mds.server.support.Guards;

/**
 * 产品（Product）管理——产品管理域主数据。
 *
 * <p>权限 {@code mds:product:*}（控制器层把关）。行业通用口径（2026-11-25 定稿）：
 * usage_type 5 值（PRODUCTION/ENGINEERING/EXPERIMENT/TEST/NPW），NPW 须带 npw_type
 * 二级细分；tech_code 须引用已存在的制程技术；product_code 全局唯一建后不可改。</p>
 */
@Service
@RequiredArgsConstructor
public class ProductAdminService {

    /** 产品用途类型（5 值，锚 SEMI E10/E79 产品片 vs 非产品片口径；2026-11-25 定稿）。 */
    private static final Set<String> USAGE_TYPES = Set.of("PRODUCTION", "ENGINEERING", "EXPERIMENT", "TEST", "NPW");

    /** NPW 二级细分（SEMI M8/M38 应用类锚：MONITOR/DUMMY/SEASON/LITHO/GENERIC）。 */
    private static final Set<String> NPW_TYPES = Set.of("MONITOR", "DUMMY", "SEASON", "LITHO", "GENERIC");

    /** 数据字典码（V7 种子）：产品分组 / 衬底材料；V35：晶圆尺寸。 */
    public static final String DICT_PRODUCT_GROUP = "mds.product_group";
    public static final String DICT_SUBSTRATE_TYPE = "mds.substrate_type";
    public static final String DICT_WAFER_SIZE = "mds.wafer_size";

    private final CimProductRepository productRepository;
    private final CimTechnologyRepository technologyRepository;
    private final SysDictService dictService;
    private final NamingRuleAdminService namingRuleService;
    /** MDS → MES 主数据分发：产品启停/变更同事务发事件（MQ 未装配时 no-op）。 */
    private final com.cim.mds.server.distribution.MdReleasePublisher mdReleasePublisher;

    // ------------------------------------------------------------------ 视图 / 请求

    public record ProductView(String id, String productCode, String productName, String techCode,
                              String usageType, String npwType, String productGroup, String substrateType,
                              String waferSize, java.math.BigDecimal dieSizeX, java.math.BigDecimal dieSizeY,
                              String qtyUnitMode, Integer pilotQty, Integer pilotEveryN,
                              String owner, String remark, Boolean enabled, String description,
                              Boolean occupied, String occupiedBy) {
    }

    public record ProductReq(String productCode, String productName, String techCode,
                             String usageType, String npwType, String productGroup, String substrateType,
                             String waferSize, java.math.BigDecimal dieSizeX, java.math.BigDecimal dieSizeY,
                             String qtyUnitMode, Integer pilotQty, Integer pilotEveryN,
                             String owner, String remark, Boolean enabled, String description) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<ProductView> list(String keyword) {
        return productRepository.search(Guards.blankToNull(keyword)).stream()
                .map(ProductAdminService::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public ProductView create(ProductReq req) {
        Guards.requireText(req.productName(), "productName");
        Map<String, String> ctx = req.techCode() == null || req.techCode().isBlank()
                ? Map.of() : Map.of("tech", req.techCode().trim());
        String code = namingRuleService.apply(NamingRuleAdminService.OBJ_PRODUCT,
                req.productCode(), ctx);
        if (productRepository.findByProductCodeAndDeletedFalse(code).isPresent()) {
            throw new BizException(BizCode.DATA_DUPLICATE, "产品编码已存在: " + code);
        }
        CimProduct entity = new CimProduct();
        entity.setProductCode(code);
        apply(entity, req);
        CimProduct saved = productRepository.save(entity);
        publish(saved);
        return toView(saved);
    }

    @Transactional
    public ProductView update(String id, ProductReq req) {
        CimProduct entity = requireProduct(id);
        Guards.requireText(req.productName(), "productName");
        assertNotLockedByOther(entity.getOccupied(), entity.getOccupiedBy());
        // productCode 是全局唯一主标识（MES 按 code 引用）：建后不可改
        entity.setProductName(req.productName().trim());
        entity.setRemark(req.remark());
        entity.setDescription(req.description());
        entity.setEnabled(req.enabled() == null || req.enabled());
        applyOptional(entity, req);
        clearLock(entity);
        CimProduct saved = productRepository.save(entity);
        publish(saved);
        return toView(saved);
    }

    @Transactional
    public void delete(String id) {
        CimProduct entity = requireProduct(id);
        assertNotLockedByOther(entity.getOccupied(), entity.getOccupiedBy());
        entity.setDeleted(Boolean.TRUE);
        CimProduct saved = productRepository.save(entity);
        // 删除 = 下游不再可选，按禁用发布（幂等：state=DISABLED）
        mdReleasePublisher.publishProduct(
                new com.cim.mds.server.distribution.MdReleasePublisher.ProductState(
                        saved.getId(), saved.getProductCode(), saved.getProductName(),
                        saved.getVersion(), saved.getTenantId()),
                false);
    }

    // ------------------------------------------------------------------ 内部

    /** 产品变更经 outbox 发 MES（值对象，不直引本域实体到 distribution 包）。 */
    private void publish(CimProduct p) {
        mdReleasePublisher.publishProduct(
                new com.cim.mds.server.distribution.MdReleasePublisher.ProductState(
                        p.getId(), p.getProductCode(), p.getProductName(),
                        p.getVersion(), p.getTenantId()),
                !Boolean.FALSE.equals(p.getEnabled()));
    }

    private CimProduct requireProduct(String id) {
        return productRepository.findById(id)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()))
                .orElseThrow(() -> new BizException(BizCode.DATA_NOT_FOUND, "产品不存在: " + id));
    }

    private void apply(CimProduct entity, ProductReq req) {
        // code 由 create 的命名规则守门生成后先行落位（可能为 null），此处只兜底补
        if (entity.getProductCode() == null) {
            entity.setProductCode(req.productCode() == null ? null : req.productCode().trim());
        }
        entity.setProductName(req.productName().trim());
        entity.setRemark(req.remark());
        entity.setDescription(req.description());
        entity.setEnabled(req.enabled() == null || req.enabled());
        applyOptional(entity, req);
    }

    /** 分类/引用字段（create 与 update 共用同一套校验）。 */
    private void applyOptional(CimProduct entity, ProductReq req) {
        String usage = req.usageType() == null || req.usageType().isBlank()
                ? "PRODUCTION" : req.usageType().trim();
        if (!USAGE_TYPES.contains(usage)) {
            throw new BizException(BizCode.PARAM_INVALID,
                    "usageType 只支持 PRODUCTION/ENGINEERING/EXPERIMENT/TEST/NPW: " + usage);
        }
        // NPW 二级细分守门：NPW 必填且在词表内；非 NPW 必须为空
        String npw = Guards.blankToNull(req.npwType());
        if ("NPW".equals(usage)) {
            if (npw == null) {
                throw new BizException(BizCode.PARAM_INVALID, "NPW 产品必须指定 npwType");
            }
            if (!NPW_TYPES.contains(npw)) {
                throw new BizException(BizCode.PARAM_INVALID,
                        "npwType 只支持 MONITOR/DUMMY/SEASON/LITHO/GENERIC: " + npw);
            }
        } else if (npw != null) {
            throw new BizException(BizCode.PARAM_INVALID, "仅 NPW 产品可指定 npwType");
        }
        entity.setUsageType(usage);
        entity.setNpwType(npw);
        // tech_code 引用守门：填了就必须是库内有效制程技术
        String techCode = Guards.blankToNull(req.techCode());
        if (techCode != null && technologyRepository.findByTechCodeAndDeletedFalse(techCode).isEmpty()) {
            throw new BizException(BizCode.DATA_NOT_FOUND, "制程技术不存在: " + techCode);
        }
        entity.setTechCode(techCode);
        // 分类字段挂数据字典（V7）：落库存 itemKey，保存时校验必须在字典启用项内
        entity.setProductGroup(requireDictItem(DICT_PRODUCT_GROUP, req.productGroup(), "productGroup"));
        entity.setSubstrateType(requireDictItem(DICT_SUBSTRATE_TYPE, req.substrateType(), "substrateType"));
        entity.setWaferSize(requireDictItem(DICT_WAFER_SIZE, req.waferSize(), "waferSize"));
        entity.setDieSizeX(req.dieSizeX());
        entity.setDieSizeY(req.dieSizeY());
        applyWipCaliber(entity, req);
        entity.setOwner(Guards.blankToNull(req.owner()));
    }

    /** V42 数量口径 + Pilot 配对（成对守门：pilotEveryN 有值必须 pilotQty 有值，反之亦然，且均 >0）。 */
    private void applyWipCaliber(CimProduct entity, ProductReq req) {
        String mode = req.qtyUnitMode() == null || req.qtyUnitMode().isBlank()
                ? CimProduct.QTY_WAFER : req.qtyUnitMode().trim();
        if (!CimProduct.QTY_WAFER.equals(mode) && !CimProduct.QTY_DIE.equals(mode)) {
            throw new BizException(BizCode.PARAM_INVALID,
                    "qtyUnitMode 只支持 WAFER/DIE: " + mode);
        }
        entity.setQtyUnitMode(mode);
        Integer pilotQty = req.pilotQty();
        Integer pilotEveryN = req.pilotEveryN();
        boolean hasQty = pilotQty != null;
        boolean hasEveryN = pilotEveryN != null;
        if (hasQty != hasEveryN) {
            throw new BizException(BizCode.PARAM_INVALID,
                    "Pilot 配对规则需成对配置：pilotQty 与 pilotEveryN");
        }
        if (hasQty && (pilotQty <= 0 || pilotEveryN <= 0)) {
            throw new BizException(BizCode.PARAM_INVALID,
                    "pilotQty 与 pilotEveryN 必须大于 0");
        }
        entity.setPilotQty(pilotQty);
        entity.setPilotEveryN(pilotEveryN);
    }

    /** 字典值守门：非空值必须是该字典的启用 itemKey（防自由文本把分类打散）。 */
    private String requireDictItem(String dictCode, String value, String field) {
        String v = Guards.blankToNull(value);
        if (v == null) {
            return null;
        }
        boolean hit = dictService.items(dictCode).stream().anyMatch(i -> v.equals(i.getItemKey()));
        if (!hit) {
            throw new BizException(BizCode.PARAM_INVALID,
                    field + " 不在数据字典 " + dictCode + " 内: " + v);
        }
        return v;
    }

    private static ProductView toView(CimProduct p) {
        return new ProductView(p.getId(), p.getProductCode(), p.getProductName(), p.getTechCode(),
                p.getUsageType(), p.getNpwType(), p.getProductGroup(), p.getSubstrateType(),
                p.getWaferSize(), p.getDieSizeX(), p.getDieSizeY(),
                p.getQtyUnitMode(), p.getPilotQty(), p.getPilotEveryN(),
                p.getOwner(), p.getRemark(), p.getEnabled(), p.getDescription(),
                p.getOccupied(), p.getOccupiedBy());
    }

    /** 编辑锁守门：被他人占用即拒绝（与位置五层同口径）。 */
    private static void assertNotLockedByOther(boolean occupied, String occupiedBy) {
        if (occupied && occupiedBy != null && !occupiedBy.equals(EditLockSupport.currentUser())) {
            throw new BizException(BizCode.OPERATION_NOT_ALLOWED,
                    "该记录正在被 " + occupiedBy + " 编辑，暂不能修改或删除");
        }
    }

    /** 保存成功后清编辑锁（与数据保存同一事务）。 */
    private static void clearLock(EditLockDefData entity) {
        entity.setOccupied(Boolean.FALSE);
        entity.setOccupiedBy(null);
        entity.setOccupiedAt(null);
    }


}
