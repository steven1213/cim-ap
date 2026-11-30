package com.cim.mds.server.wiprule;

import java.time.LocalDateTime;
import java.util.List;

import com.cim.mds.server.edc.CimEdcParamSet;
import com.cim.mds.server.edc.CimEdcParamSetRepository;
import com.cim.mds.server.equipment.CimEquipment;
import com.cim.mds.server.equipment.CimEquipmentRepository;
import com.cim.mds.server.inspection.CimInspectionStd;
import com.cim.mds.server.inspection.CimInspectionStdRepository;
import com.cim.mds.server.site.CimProduct;
import com.cim.mds.server.site.CimProductRepository;
import com.cim.mds.server.wafemap.CimWaferMapTemplate;
import com.cim.mds.server.wafemap.CimWaferMapTemplateRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * WIP 规则域演示数据种子（V40/V41）——五域一整套可操作闭环，幂等 ensure。
 *
 * <p>用 Java 种子而非 Flyway SQL（与 {@code EdcDemoSeed} 同理）：ApplicationRunner
 * 迁移后运行、按业务码查重「存在即跳过」，页面上的手工修改不被冲掉。</p>
 *
 * <p>数据链：5 个派工优先级（HOT/RUSH/NORMAL/TRIAL/REWORK，NORMAL=开批默认，
 * TRIAL→NORMAL→RUSH→HOT 三段升级链）→ 7 个 Hold 类型（type_key 七类固定枚举
 * 全量落齐，覆盖 scope 四级与放行条件矩阵三要素）→ 2 条合批对齐规则
 * （PROD-01 同节点对齐带尾批阈值 / PROD-02 同工序类型对齐）→ 4 条设备资格
 * （刻蚀机 PPID-A 有效 LOCK + 通用资格 WARN + 历史过期记录演示「过期锁机」
 * 运行时判定 + 光刻机通用有效）→ 3 条抽检计划（每 N 批绑检验标准带动态加严 /
 * 按机台计频随机抽片绑 EDC 参数集 / 时间间隔抽片）。</p>
 *
 * <p>依赖产物全部为静态迁移种子（V6 产品 / V7 机台 / V33 检验标准）或
 * {@code EdcDemoSeed} 参数集（EDCSET-ETCH/LITHO），不依赖任何 Runner 时序；
 * 失败仅告警不阻断启动，管理员可在页面手工补建。</p>
 */
public final class WipRuleDemoSeed {

    private WipRuleDemoSeed() {}

    @Slf4j
    @Service
    @RequiredArgsConstructor
    static class SeedService {

        private final CimLotPriorityRepository lotPriorityRepository;
        private final CimHoldTypeRepository holdTypeRepository;
        private final CimBatchRuleRepository batchRuleRepository;
        private final CimEquipmentQualRepository equipQualRepository;
        private final CimSamplingPlanRepository samplingPlanRepository;
        private final CimProductRepository productRepository;
        private final CimEquipmentRepository equipmentRepository;
        private final CimInspectionStdRepository inspectionStdRepository;
        private final CimEdcParamSetRepository edcParamSetRepository;
        private final CimWaferMapTemplateRepository waferMapRepository;

        // ------------------------------------------------------------------ 种子定义

        /** 优先级种子定义（escalateTo 按创建顺序后向引用：目标先建）。 */
        record PriorityDef(String code, String name, int score, String escalateTo,
                           int escalateHours, boolean defaultFlag) {}

        static final List<PriorityDef> PRIORITIES = List.of(
                new PriorityDef("HOT", "急单", 500, null, 0, false),
                new PriorityDef("RUSH", "加急", 400, "HOT", 24, false),
                new PriorityDef("NORMAL", "量产", 100, "RUSH", 72, true),
                new PriorityDef("TRIAL", "试样", 50, "NORMAL", 48, false),
                new PriorityDef("REWORK", "返工", 30, null, 0, false));

        /** Hold 类型种子定义（type_key 七类固定枚举全量）。 */
        record HoldDef(String typeKey, String typeName, String scope, String releaseRoles,
                       boolean mrb, boolean ocap, int sortNo) {}

        static final List<HoldDef> HOLDS = List.of(
                new HoldDef("MAN", "人工暂停", "LOT,WAFER", null, false, false, 10),
                new HoldDef("AUTO", "自动暂停（OOC/SPC 触发）", "LOT", null, false, true, 20),
                new HoldDef("FUTURE", "预留暂停（排程预占）", "LOT,WAFER", null, false, false, 30),
                new HoldDef("ENG", "工程验证", "LOT,WAFER,EQUIP", "ENG", false, true, 40),
                new HoldDef("QUAL", "质量扣留", "LOT,WAFER,EQUIP", "QUALITY", true, false, 50),
                new HoldDef("CUST", "客户暂停", "LOT", "QUALITY", true, false, 60),
                new HoldDef("LOAN", "借用/外借", "LOT,WAFER", "SUPERVISOR", false, false, 70));

        @Transactional
        public void seed() {
            seedPriorities();
            seedHoldTypes();
            seedBatchRules();
            seedEquipQuals();
            seedSamplingPlans();
            seedWaferMaps();
        }

        // ------------------------------------------------------------------ 各域

        private void seedPriorities() {
            int created = 0;
            for (PriorityDef def : PRIORITIES) {
                if (lotPriorityRepository.existsByPriorityCodeAndDeletedFalse(def.code())) {
                    continue;
                }
                CimLotPriority p = new CimLotPriority();
                p.setPriorityCode(def.code());
                p.setPriorityName(def.name());
                p.setScore(def.score());
                p.setDefaultFlag(def.defaultFlag());
                if (def.escalateTo() != null) {
                    p.setEscalateAfterHours(java.math.BigDecimal.valueOf(def.escalateHours()));
                    p.setEscalateToCode(def.escalateTo());
                }
                lotPriorityRepository.save(p);
                created++;
            }
            // 默认等级互斥兜底（手工置过默认时种子不清：只在全库无默认时补 NORMAL）
            if (lotPriorityRepository.findAllByDefaultFlagTrueAndDeletedFalse().isEmpty()) {
                lotPriorityRepository.findByPriorityCodeAndDeletedFalse("NORMAL")
                        .ifPresent(p -> {
                            p.setDefaultFlag(Boolean.TRUE);
                            lotPriorityRepository.save(p);
                        });
            }
            if (created > 0) {
                log.info("[seed-wiprule] lot priorities created={}", created);
            }
        }

        private void seedHoldTypes() {
            int created = 0;
            for (HoldDef def : HOLDS) {
                if (holdTypeRepository.existsByTypeKeyAndDeletedFalse(def.typeKey())) {
                    continue;
                }
                CimHoldType h = new CimHoldType();
                h.setTypeKey(def.typeKey());
                h.setTypeName(def.typeName());
                h.setScope(def.scope());
                h.setReleaseRoles(def.releaseRoles());
                h.setRequiresMrb(def.mrb());
                h.setRequiresOcapClosed(def.ocap());
                h.setSortNo(def.sortNo());
                holdTypeRepository.save(h);
                created++;
            }
            if (created > 0) {
                log.info("[seed-wiprule] hold types created={}", created);
            }
        }

        private void seedBatchRules() {
            int created = 0;
            created += seedBatchRule("PROD-01", "BR-PROD01-STD", "SAME_NODE", true, 3,
                    "量产产品同节点合批，尾批 3 片并入前批");
            created += seedBatchRule("PROD-02", "BR-PROD02-STEP", "SAME_STEP_TYPE", true, null,
                    "PMIC 同工序类型合批（不限尾批）");
            if (created > 0) {
                log.info("[seed-wiprule] batch rules created={}", created);
            }
        }

        private int seedBatchRule(String productCode, String ruleCode, String alignMode,
                                  boolean keepBalance, Integer tailend, String description) {
            if (batchRuleRepository.existsByRuleCodeAndDeletedFalse(ruleCode)) {
                return 0;
            }
            CimProduct product = productRepository.findByProductCodeAndDeletedFalse(productCode)
                    .orElse(null);
            if (product == null) {
                log.warn("[seed-wiprule] batch rule {} skipped: product {} not found",
                        ruleCode, productCode);
                return 0;
            }
            CimBatchRule r = new CimBatchRule();
            r.setRuleCode(ruleCode);
            r.setProductId(product.getId());
            r.setAlignMode(alignMode);
            r.setKeepQtyBalance(keepBalance);
            r.setTailendMinQty(tailend);
            r.setDescription(description);
            batchRuleRepository.save(r);
            return 1;
        }

        private void seedEquipQuals() {
            LocalDateTime now = LocalDateTime.now().withNano(0);
            int created = 0;
            created += seedQual("EQP-ETCH-01", "PPID-ETCH-A", null,
                    CimEquipmentQual.STATE_QUALIFIED, now.minusDays(30), now.plusDays(180),
                    CimEquipmentQual.ACTION_LOCK, "刻蚀机 PPID-ETCH-A 有效资格（过期锁机）");
            created += seedQual("EQP-ETCH-01", null, null,
                    CimEquipmentQual.STATE_QUALIFIED, now.minusDays(7), now.plusDays(90),
                    CimEquipmentQual.ACTION_WARN, "刻蚀机通用资格（不限配方，过期仅提示）");
            created += seedQual("EQP-ETCH-01", "PPID-ETCH-OLD", null,
                    CimEquipmentQual.STATE_QUALIFIED, now.minusDays(180), now.minusDays(30),
                    CimEquipmentQual.ACTION_LOCK, "历史过期资格（check 判定 EXPIRED+LOCK 演示）");
            created += seedQual("EQP-LITHO-01", null, null,
                    CimEquipmentQual.STATE_QUALIFIED, now.minusDays(15), now.plusDays(120),
                    CimEquipmentQual.ACTION_LOCK, "光刻机通用资格（有效）");
            if (created > 0) {
                log.info("[seed-wiprule] equipment quals created={}", created);
            }
        }

        private int seedQual(String equipmentCode, String recipeRef, String productId,
                             String state, LocalDateTime from, LocalDateTime to,
                             String expireAction, String description) {
            // 维度判重（recipe/product 可空）：存在同设备同配方同产品的非删记录即跳过
            CimEquipment equipment = equipmentRepository
                    .findByEquipmentCodeAndDeletedFalse(equipmentCode).orElse(null);
            if (equipment == null) {
                log.warn("[seed-wiprule] equipment qual skipped: {} not found", equipmentCode);
                return 0;
            }
            String finalRecipe = recipeRef;
            String finalProduct = productId;
            boolean exists = equipQualRepository.findAllByEquipmentIdAndDeletedFalseAndEnabledTrue(
                            equipment.getId()).stream()
                    .anyMatch(q -> java.util.Objects.equals(q.getRecipeRef(), finalRecipe)
                            && java.util.Objects.equals(q.getProductId(), finalProduct));
            if (exists) {
                return 0;
            }
            CimEquipmentQual q = new CimEquipmentQual();
            q.setEquipmentId(equipment.getId());
            q.setRecipeRef(finalRecipe);
            q.setProductId(finalProduct);
            q.setQualState(state);
            q.setEffectiveFrom(from);
            q.setEffectiveTo(to);
            q.setExpireAction(expireAction);
            q.setDescription(description);
            equipQualRepository.save(q);
            return 1;
        }

        private void seedSamplingPlans() {
            LocalDateTime now = LocalDateTime.now().withNano(0);
            int created = 0;

            // 1) 每 10 批抽 1 次，首尾各取 2 片，绑 CIS 检验标准，失败加严
            if (!samplingPlanRepository.existsByPlanCodeAndDeletedFalse("SP-CIS-APPEARANCE")) {
                CimInspectionStd std = inspectionStdRepository
                        .findByStdCodeAndDeletedFalse("INS-CIS-01").orElse(null);
                CimSamplingPlan p = new CimSamplingPlan();
                p.setPlanCode("SP-CIS-APPEARANCE");
                p.setPlanName("CIS 外观抽检（每 10 批·首尾 2 片）");
                p.setLevel(CimSamplingPlan.LEVEL_LOT);
                p.setFrequencyType(CimSamplingPlan.FREQ_EVERY_N_LOTS);
                p.setFrequencyValue(10);
                p.setPickRule(CimSamplingPlan.PICK_FIRST_LAST);
                p.setPickValue(2);
                if (std != null) {
                    p.setInspectionStdId(std.getId());
                }
                p.setTightenOnFail(true);
                p.setDescription("每 10 批触发一次外观检验；失败后频率减半（动态加严）");
                samplingPlanRepository.save(p);
                created++;
            }

            // 2) 按机台计频，随机抽 25% 片，绑光刻 EDC 参数集
            if (!samplingPlanRepository.existsByPlanCodeAndDeletedFalse("SP-LITHO-EDC")) {
                CimEdcParamSet set = edcParamSetRepository
                        .findBySetCodeAndDeletedFalse("EDCSET-LITHO").orElse(null);
                CimSamplingPlan p = new CimSamplingPlan();
                p.setPlanCode("SP-LITHO-EDC");
                p.setPlanName("光刻膜厚抽测（按机台·随机 25%）");
                p.setLevel(CimSamplingPlan.LEVEL_WAFER);
                p.setFrequencyType(CimSamplingPlan.FREQ_BY_EQUIP);
                p.setPickRule(CimSamplingPlan.PICK_RANDOM);
                p.setPickValue(25);
                if (set != null) {
                    p.setEdcParamSetId(set.getId());
                }
                p.setTightenOnFail(false);
                p.setDescription("每机台每批随机抽 25% 的片测膜厚，采集走 EDCSET-LITHO");
                samplingPlanRepository.save(p);
                created++;
            }

            // 3) 每 240 分钟一轮，固定抽 1 片（时间驱动，不绑标准/参数集）
            if (!samplingPlanRepository.existsByPlanCodeAndDeletedFalse("SP-PARTICLE-TIMER")) {
                CimSamplingPlan p = new CimSamplingPlan();
                p.setPlanCode("SP-PARTICLE-TIMER");
                p.setPlanName("颗粒监控抽测（每 4 小时·固定 1 片）");
                p.setLevel(CimSamplingPlan.LEVEL_WAFER);
                p.setFrequencyType(CimSamplingPlan.FREQ_BY_INTERVAL);
                p.setFrequencyValue(240);
                p.setPickRule(CimSamplingPlan.PICK_FIXED);
                p.setPickValue(1);
                p.setTightenOnFail(false);
                p.setDescription("每 4 小时定时抽 1 片做颗粒监控（时间驱动，不依赖批次计数）");
                samplingPlanRepository.save(p);
                created++;
            }
            if (created > 0) {
                log.info("[seed-wiprule] sampling plans created={}", created);
            }
        }

        /** Wafer Map 模板（V44）：6 寸平边标准网格 + 8 寸豁口高密度网格。 */
        private void seedWaferMaps() {
            int created = 0;
            if (!waferMapRepository.existsByTemplateCodeAndDeletedFalse("WM-6IN-STD")) {
                CimWaferMapTemplate t = new CimWaferMapTemplate();
                t.setTemplateCode("WM-6IN-STD");
                t.setTemplateName("6 寸标准 die 网格（平边）");
                t.setWaferSize("6");
                t.setGridRows(13);
                t.setGridCols(13);
                t.setDieWidthUm(8000);
                t.setDieHeightUm(8000);
                t.setNotchOrFlat(CimWaferMapTemplate.FLAT);
                t.setDieOrigin(CimWaferMapTemplate.ORIGIN_UPPER_LEFT);
                t.setDescription("6 寸线 CP 交接收口标准模板：13×13 网格 + die 坐标，gooddie 位图归运行域");
                waferMapRepository.save(t);
                created++;
            }
            if (!waferMapRepository.existsByTemplateCodeAndDeletedFalse("WM-8IN-DENSE")) {
                CimWaferMapTemplate t = new CimWaferMapTemplate();
                t.setTemplateCode("WM-8IN-DENSE");
                t.setTemplateName("8 寸高密度 die 网格（豁口）");
                t.setWaferSize("8");
                t.setGridRows(31);
                t.setGridCols(27);
                t.setDieWidthUm(4200);
                t.setDieHeightUm(4600);
                t.setNotchOrFlat(CimWaferMapTemplate.NOTCH);
                t.setDieOrigin(CimWaferMapTemplate.ORIGIN_LOWER_LEFT);
                t.setDescription("8 寸混线产品 FT 交界映射模板：31×27 网格，原点左下角");
                waferMapRepository.save(t);
                created++;
            }
            if (created > 0) {
                log.info("[seed-wiprule] wafer map templates created={}", created);
            }
        }
    }

    @Slf4j
    @Component
    @Order(Ordered.LOWEST_PRECEDENCE)
    static class SeedRunner implements ApplicationRunner {

        private final SeedService seedService;

        SeedRunner(SeedService seedService) {
            this.seedService = seedService;
        }

        @Override
        public void run(ApplicationArguments args) {
            try {
                seedService.seed();
            } catch (Exception e) {
                log.warn("[seed-wiprule] seed failed (non-blocking): {}", e.getMessage());
            }
        }
    }
}
