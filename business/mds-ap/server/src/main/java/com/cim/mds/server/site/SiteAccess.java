package com.cim.mds.server.site;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * 主数据位置域跨域查询门面——其它业务域（flow/edc/consumable/wiprule/equipment）
 * 依赖 site 数据的唯一入口（R2 边收敛，见 docs/business/mds-ap/server/arch-review-2026-11-30.md）。
 *
 * <p>规则：跨域<b>禁止</b>直接 import {@code CimProduct} 等实体/仓储
 * （{@code MdsPackageBoundaryTest} 棘轮守门）；统一经本门面查询，
 * 跨域只见标量与 {@link ProductBrief} / {@link LocationBrief} 摘要投影。</p>
 */
@Service
@RequiredArgsConstructor
public class SiteAccess {

    private final CimProductRepository productRepository;
    private final CimTechnologyRepository technologyRepository;
    private final CimFabRepository fabRepository;
    private final CimAreaRepository areaRepository;
    private final CimBayRepository bayRepository;
    private final CimStageRepository stageRepository;

    /** 产品摘要——跨域可见的最小产品投影。 */
    public record ProductBrief(String id, String productCode, String productName, String usageType) {
    }

    /** 位置摘要——层级 + 上溯位置链码（STAGE 不带 areaCode，bay 直挂 fab 口径与设备域 ctx 一致）。 */
    public record LocationBrief(String id, String code,
                                String fabCode, String areaCode, String bayCode, String stageCode) {
    }

    // ------------------------------------------------------------------ 产品

    /** 按 code 取未删产品摘要（不存在/已删返回空）。 */
    @Transactional(readOnly = true)
    public Optional<ProductBrief> productByCode(String productCode) {
        return productRepository.findByProductCodeAndDeletedFalse(productCode)
                .map(SiteAccess::brief);
    }

    /** 按 id 取未删产品摘要。 */
    @Transactional(readOnly = true)
    public Optional<ProductBrief> productById(String productId) {
        return productRepository.findById(productId)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()))
                .map(SiteAccess::brief);
    }

    /** 按 id 判产品存在（未删）。 */
    @Transactional(readOnly = true)
    public boolean productIdExists(String productId) {
        return productById(productId).isPresent();
    }

    // ------------------------------------------------------------------ 制程技术

    /** 制程技术码存在（流程/工序 techCode 引用校验）。 */
    @Transactional(readOnly = true)
    public boolean technologyExists(String techCode) {
        return technologyRepository.findByTechCodeAndDeletedFalse(techCode).isPresent();
    }

    // ------------------------------------------------------------------ 位置（FAB/AREA/BAY/STAGE）

    /**
     * 按 id 取位置摘要（level ∈ FAB/AREA/BAY/STAGE；未删）。
     * 摘要携带上溯链码（fab/area/bay/stage 各级，按层级所能提供的填充）。
     */
    @Transactional(readOnly = true)
    public Optional<LocationBrief> locationById(String level, String locationId) {
        if (!StringUtils.hasText(locationId)) {
            return Optional.empty();
        }
        return switch (level) {
            case "FAB" -> fabRepository.findById(locationId)
                    .filter(f -> !Boolean.TRUE.equals(f.getDeleted()))
                    .map(f -> new LocationBrief(f.getId(), f.getFabCode(),
                            f.getFabCode(), null, null, null));
            case "AREA" -> areaRepository.findById(locationId)
                    .filter(a -> !Boolean.TRUE.equals(a.getDeleted()))
                    .map(a -> new LocationBrief(a.getId(), a.getAreaCode(),
                            a.getFabCode(), a.getAreaCode(), null, null));
            case "BAY" -> bayRepository.findById(locationId)
                    .filter(b -> !Boolean.TRUE.equals(b.getDeleted()))
                    .map(b -> new LocationBrief(b.getId(), b.getBayCode(),
                            b.getFabCode(), b.getAreaCode(), b.getBayCode(), null));
            case "STAGE" -> stageRepository.findById(locationId)
                    .filter(s -> !Boolean.TRUE.equals(s.getDeleted()))
                    .map(s -> new LocationBrief(s.getId(), s.getStageCode(),
                            s.getFabCode(), null, s.getBayCode(), s.getStageCode()));
            default -> Optional.empty();
        };
    }

    /** 按 id 判位置存在（level ∈ FAB/AREA/BAY/STAGE；未删）。 */
    @Transactional(readOnly = true)
    public boolean locationExists(String level, String locationId) {
        return locationById(level, locationId).isPresent();
    }

    private static ProductBrief brief(CimProduct p) {
        return new ProductBrief(p.getId(), p.getProductCode(), p.getProductName(), p.getUsageType());
    }
}
