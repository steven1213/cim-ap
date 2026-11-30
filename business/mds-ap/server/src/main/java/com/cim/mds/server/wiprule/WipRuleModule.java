package com.cim.mds.server.wiprule;

import com.cim.mds.server.meta.MdsDomainModule;
import com.cim.mds.server.meta.MdsRoles;
import com.cim.mds.server.meta.MenuDef;
import com.cim.mds.server.meta.PermDef;
import com.cim.mds.server.meta.TextDef;
import com.cim.mds.server.security.MdsPermissions;
import com.cim.system.menu.MenuType;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * WIP 规则域模块（V40/V44）——本域全部接线（权限种子/角色授权/菜单/译文/业务文案/
 * 编辑锁）的<b>单一事实源</b>。派工优先级 / Hold 类型 / 合批对齐规则 / 设备资格 /
 * 抽检计划，MES 执行层的口径源。
 */
@Component
public class WipRuleModule implements MdsDomainModule {

    @Override
    public String key() {
        return "wiprule";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.LOTP_VIEW, "派工优先级查看"),
                new PermDef(MdsPermissions.LOTP_CREATE, "派工优先级新建"),
                new PermDef(MdsPermissions.LOTP_UPDATE, "派工优先级编辑/升级规则"),
                new PermDef(MdsPermissions.LOTP_DELETE, "派工优先级删除"),
                new PermDef(MdsPermissions.HOLD_TYPE_VIEW, "Hold 类型查看"),
                new PermDef(MdsPermissions.HOLD_TYPE_CREATE, "Hold 类型新建"),
                new PermDef(MdsPermissions.HOLD_TYPE_UPDATE, "Hold 类型编辑/放行条件"),
                new PermDef(MdsPermissions.HOLD_TYPE_DELETE, "Hold 类型删除"),
                new PermDef(MdsPermissions.BATCH_RULE_VIEW, "合批对齐规则查看"),
                new PermDef(MdsPermissions.BATCH_RULE_CREATE, "合批对齐规则新建"),
                new PermDef(MdsPermissions.BATCH_RULE_UPDATE, "合批对齐规则编辑"),
                new PermDef(MdsPermissions.BATCH_RULE_DELETE, "合批对齐规则删除"),
                new PermDef(MdsPermissions.EQUAL_VIEW, "设备资格查看"),
                new PermDef(MdsPermissions.EQUAL_CREATE, "设备资格新建"),
                new PermDef(MdsPermissions.EQUAL_UPDATE, "设备资格编辑/生效期"),
                new PermDef(MdsPermissions.EQUAL_DELETE, "设备资格删除"),
                new PermDef(MdsPermissions.SAMPLING_VIEW, "抽检计划查看"),
                new PermDef(MdsPermissions.SAMPLING_CREATE, "抽检计划新建"),
                new PermDef(MdsPermissions.SAMPLING_UPDATE, "抽检计划编辑/频率抽片口径"),
                new PermDef(MdsPermissions.SAMPLING_DELETE, "抽检计划删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(
                        MdsPermissions.LOTP_VIEW, MdsPermissions.LOTP_CREATE, MdsPermissions.LOTP_UPDATE,
                        MdsPermissions.HOLD_TYPE_VIEW, MdsPermissions.HOLD_TYPE_CREATE, MdsPermissions.HOLD_TYPE_UPDATE,
                        MdsPermissions.BATCH_RULE_VIEW, MdsPermissions.BATCH_RULE_CREATE, MdsPermissions.BATCH_RULE_UPDATE,
                        MdsPermissions.EQUAL_VIEW, MdsPermissions.EQUAL_CREATE, MdsPermissions.EQUAL_UPDATE,
                        MdsPermissions.SAMPLING_VIEW, MdsPermissions.SAMPLING_CREATE, MdsPermissions.SAMPLING_UPDATE),
                MdsRoles.VIEWER, List.of(
                        MdsPermissions.LOTP_VIEW, MdsPermissions.HOLD_TYPE_VIEW, MdsPermissions.BATCH_RULE_VIEW,
                        MdsPermissions.EQUAL_VIEW, MdsPermissions.SAMPLING_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // —— WIP 规则分组（本域独占，随模块走）——
        m.add(new MenuDef("grp.wip", null, MenuType.DIR, null, null, "mds.nav.group.wip", null, null, 39));
        m.add(new MenuDef("lotPriorities", "grp.wip", MenuType.MENU, "/lot-priorities", "LotPriorityPage",
                "mds.nav.lotPriorities", "arrow-up", MdsPermissions.LOTP_VIEW, 10));
        m.add(new MenuDef("btn.lotPriority.create", "lotPriorities", MenuType.BUTTON, null, null,
                "mds.nav.lotPriorities.action.create", null, MdsPermissions.LOTP_CREATE, 10));
        m.add(new MenuDef("btn.lotPriority.update", "lotPriorities", MenuType.BUTTON, null, null,
                "mds.nav.lotPriorities.action.update", null, MdsPermissions.LOTP_UPDATE, 20));
        m.add(new MenuDef("btn.lotPriority.delete", "lotPriorities", MenuType.BUTTON, null, null,
                "mds.nav.lotPriorities.action.delete", null, MdsPermissions.LOTP_DELETE, 30));
        m.add(new MenuDef("holdTypes", "grp.wip", MenuType.MENU, "/hold-types", "HoldTypePage",
                "mds.nav.holdTypes", "pause", MdsPermissions.HOLD_TYPE_VIEW, 20));
        m.add(new MenuDef("btn.holdType.create", "holdTypes", MenuType.BUTTON, null, null,
                "mds.nav.holdTypes.action.create", null, MdsPermissions.HOLD_TYPE_CREATE, 10));
        m.add(new MenuDef("btn.holdType.update", "holdTypes", MenuType.BUTTON, null, null,
                "mds.nav.holdTypes.action.update", null, MdsPermissions.HOLD_TYPE_UPDATE, 20));
        m.add(new MenuDef("btn.holdType.delete", "holdTypes", MenuType.BUTTON, null, null,
                "mds.nav.holdTypes.action.delete", null, MdsPermissions.HOLD_TYPE_DELETE, 30));
        m.add(new MenuDef("batchRules", "grp.wip", MenuType.MENU, "/batch-rules", "BatchRulePage",
                "mds.nav.batchRules", "git-merge", MdsPermissions.BATCH_RULE_VIEW, 30));
        m.add(new MenuDef("btn.batchRule.create", "batchRules", MenuType.BUTTON, null, null,
                "mds.nav.batchRules.action.create", null, MdsPermissions.BATCH_RULE_CREATE, 10));
        m.add(new MenuDef("btn.batchRule.update", "batchRules", MenuType.BUTTON, null, null,
                "mds.nav.batchRules.action.update", null, MdsPermissions.BATCH_RULE_UPDATE, 20));
        m.add(new MenuDef("btn.batchRule.delete", "batchRules", MenuType.BUTTON, null, null,
                "mds.nav.batchRules.action.delete", null, MdsPermissions.BATCH_RULE_DELETE, 30));
        m.add(new MenuDef("equipQuals", "grp.wip", MenuType.MENU, "/equip-quals", "EquipQualPage",
                "mds.nav.equipQuals", "shield-check", MdsPermissions.EQUAL_VIEW, 40));
        m.add(new MenuDef("btn.equipQual.create", "equipQuals", MenuType.BUTTON, null, null,
                "mds.nav.equipQuals.action.create", null, MdsPermissions.EQUAL_CREATE, 10));
        m.add(new MenuDef("btn.equipQual.update", "equipQuals", MenuType.BUTTON, null, null,
                "mds.nav.equipQuals.action.update", null, MdsPermissions.EQUAL_UPDATE, 20));
        m.add(new MenuDef("btn.equipQual.delete", "equipQuals", MenuType.BUTTON, null, null,
                "mds.nav.equipQuals.action.delete", null, MdsPermissions.EQUAL_DELETE, 30));
        m.add(new MenuDef("samplingPlans", "grp.wip", MenuType.MENU, "/sampling-plans", "SamplingPlanPage",
                "mds.nav.samplingPlans", "flask-conical", MdsPermissions.SAMPLING_VIEW, 50));
        m.add(new MenuDef("btn.sampling.create", "samplingPlans", MenuType.BUTTON, null, null,
                "mds.nav.samplingPlans.action.create", null, MdsPermissions.SAMPLING_CREATE, 10));
        m.add(new MenuDef("btn.sampling.update", "samplingPlans", MenuType.BUTTON, null, null,
                "mds.nav.samplingPlans.action.update", null, MdsPermissions.SAMPLING_UPDATE, 20));
        m.add(new MenuDef("btn.sampling.delete", "samplingPlans", MenuType.BUTTON, null, null,
                "mds.nav.samplingPlans.action.delete", null, MdsPermissions.SAMPLING_DELETE, 30));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.group.wip", "WIP 规则", "WIP rules"),
                new TextDef("mds.nav.lotPriorities", "派工优先级", "Lot priorities"),
                new TextDef("mds.nav.lotPriorities.action.create", "优先级·新建", "Priority · create"),
                new TextDef("mds.nav.lotPriorities.action.update", "优先级·编辑", "Priority · update"),
                new TextDef("mds.nav.lotPriorities.action.delete", "优先级·删除", "Priority · delete"),
                new TextDef("mds.nav.holdTypes", "Hold 类型", "Hold types"),
                new TextDef("mds.nav.holdTypes.action.create", "Hold 类型·新建", "Hold type · create"),
                new TextDef("mds.nav.holdTypes.action.update", "Hold 类型·编辑", "Hold type · update"),
                new TextDef("mds.nav.holdTypes.action.delete", "Hold 类型·删除", "Hold type · delete"),
                new TextDef("mds.nav.batchRules", "合批对齐规则", "Batch rules"),
                new TextDef("mds.nav.batchRules.action.create", "合批规则·新建", "Batch rule · create"),
                new TextDef("mds.nav.batchRules.action.update", "合批规则·编辑", "Batch rule · update"),
                new TextDef("mds.nav.batchRules.action.delete", "合批规则·删除", "Batch rule · delete"),
                new TextDef("mds.nav.equipQuals", "设备资格矩阵", "Equipment quals"),
                new TextDef("mds.nav.equipQuals.action.create", "资格·新建", "Qual · create"),
                new TextDef("mds.nav.equipQuals.action.update", "资格·编辑", "Qual · update"),
                new TextDef("mds.nav.equipQuals.action.delete", "资格·删除", "Qual · delete"),
                new TextDef("mds.nav.samplingPlans", "抽检计划", "Sampling plans"),
                new TextDef("mds.nav.samplingPlans.action.create", "抽检·新建", "Sampling · create"),
                new TextDef("mds.nav.samplingPlans.action.update", "抽检·编辑", "Sampling · update"),
                new TextDef("mds.nav.samplingPlans.action.delete", "抽检·删除", "Sampling · delete"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.ofEntries(
                Map.entry("mds.biz.lotp.codeDuplicate", "优先级编码 {0} 已存在"),
                Map.entry("mds.biz.lotp.notFound", "优先级等级不存在: {0}"),
                Map.entry("mds.biz.lotp.scoreRequired", "派工分值必填"),
                Map.entry("mds.biz.lotp.escalatePair", "自动升级规则需成对配置：升级阈值与目标等级"),
                Map.entry("mds.biz.lotp.escalateSelf", "升级目标不能是自身"),
                Map.entry("mds.biz.lotp.escalateTargetNotFound", "升级目标等级不存在: {0}"),
                Map.entry("mds.biz.lotp.escalateTargetScore", "升级目标 {0} 的分值({1})必须低于本等级"),
                Map.entry("mds.biz.holdType.keyInvalid", "Hold 类型键 {0} 不在固定枚举内（MAN/AUTO/FUTURE/ENG/QUAL/CUST/LOAN）"),
                Map.entry("mds.biz.holdType.keyDuplicate", "Hold 类型键 {0} 已存在"),
                Map.entry("mds.biz.holdType.notFound", "Hold 类型不存在: {0}"),
                Map.entry("mds.biz.holdType.scopeRequired", "作用范围必填"),
                Map.entry("mds.biz.holdType.scopeInvalid", "作用范围值 {0} 无效（LOT/WAFER/CARRIER/EQUIP）"),
                Map.entry("mds.biz.batchRule.codeDuplicate", "规则编码 {0} 已存在"),
                Map.entry("mds.biz.batchRule.notFound", "合批规则不存在: {0}"),
                Map.entry("mds.biz.batchRule.productNotFound", "产品不存在: {0}"),
                Map.entry("mds.biz.batchRule.productDuplicate", "该产品已存在合批对齐规则（一个产品一条）"),
                Map.entry("mds.biz.batchRule.alignInvalid", "对齐口径 {0} 无效（SAME_NODE/SAME_STEP_TYPE）"),
                Map.entry("mds.biz.batchRule.tailendInvalid", "尾批阈值不能为负数"),
                Map.entry("mds.biz.equipQual.notFound", "设备资格不存在: {0}"),
                Map.entry("mds.biz.equipQual.equipmentNotFound", "设备不存在: {0}"),
                Map.entry("mds.biz.equipQual.dimensionDuplicate", "该设备在相同配方×产品维度已存在资格记录"),
                Map.entry("mds.biz.equipQual.timePair", "生效期必须成对配置且起始早于截止"),
                Map.entry("mds.biz.equipQual.stateInvalid", "资格状态 {0} 无效（QUALIFIED/EXPIRED/SUSPENDED）"),
                Map.entry("mds.biz.equipQual.actionInvalid", "过期动作 {0} 无效（LOCK/WARN）"),
                Map.entry("mds.biz.sampling.codeDuplicate", "抽检计划编码 {0} 已存在"),
                Map.entry("mds.biz.sampling.notFound", "抽检计划不存在: {0}"),
                Map.entry("mds.biz.sampling.freqValueRequired", "该频率类型必须配置频率值且大于 0"),
                Map.entry("mds.biz.sampling.pickValueRequired", "该抽片规则必须配置抽片参数且大于 0"),
                Map.entry("mds.biz.sampling.stdNotFound", "绑定的检验标准不存在: {0}"),
                Map.entry("mds.biz.sampling.paramSetNotFound", "绑定的 EDC 参数集不存在: {0}"));
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.ofEntries(
                Map.entry("mds.biz.lotp.codeDuplicate", "Priority code {0} already exists"),
                Map.entry("mds.biz.lotp.notFound", "Lot priority not found: {0}"),
                Map.entry("mds.biz.lotp.scoreRequired", "Dispatch score is required"),
                Map.entry("mds.biz.lotp.escalatePair", "Escalation rule needs both threshold hours and target code"),
                Map.entry("mds.biz.lotp.escalateSelf", "Escalation target cannot be itself"),
                Map.entry("mds.biz.lotp.escalateTargetNotFound", "Escalation target not found: {0}"),
                Map.entry("mds.biz.lotp.escalateTargetScore", "Target {0} score({1}) must be lower than this level"),
                Map.entry("mds.biz.holdType.keyInvalid", "Hold type key {0} is not in the fixed enum (MAN/AUTO/FUTURE/ENG/QUAL/CUST/LOAN)"),
                Map.entry("mds.biz.holdType.keyDuplicate", "Hold type key {0} already exists"),
                Map.entry("mds.biz.holdType.notFound", "Hold type not found: {0}"),
                Map.entry("mds.biz.holdType.scopeRequired", "Scope is required"),
                Map.entry("mds.biz.holdType.scopeInvalid", "Scope value {0} is invalid (LOT/WAFER/CARRIER/EQUIP)"),
                Map.entry("mds.biz.batchRule.codeDuplicate", "Rule code {0} already exists"),
                Map.entry("mds.biz.batchRule.notFound", "Batch rule not found: {0}"),
                Map.entry("mds.biz.batchRule.productNotFound", "Product not found: {0}"),
                Map.entry("mds.biz.batchRule.productDuplicate", "This product already has a batch rule (one per product)"),
                Map.entry("mds.biz.batchRule.alignInvalid", "Align mode {0} is invalid (SAME_NODE/SAME_STEP_TYPE)"),
                Map.entry("mds.biz.batchRule.tailendInvalid", "Tailend threshold cannot be negative"),
                Map.entry("mds.biz.equipQual.notFound", "Equipment qual not found: {0}"),
                Map.entry("mds.biz.equipQual.equipmentNotFound", "Equipment not found: {0}"),
                Map.entry("mds.biz.equipQual.dimensionDuplicate", "A qual record already exists for this equipment at the same recipe×product dimension"),
                Map.entry("mds.biz.equipQual.timePair", "Effective period needs both from and to, with from earlier than to"),
                Map.entry("mds.biz.equipQual.stateInvalid", "Qual state {0} is invalid (QUALIFIED/EXPIRED/SUSPENDED)"),
                Map.entry("mds.biz.equipQual.actionInvalid", "Expire action {0} is invalid (LOCK/WARN)"),
                Map.entry("mds.biz.sampling.codeDuplicate", "Sampling plan code {0} already exists"),
                Map.entry("mds.biz.sampling.notFound", "Sampling plan not found: {0}"),
                Map.entry("mds.biz.sampling.freqValueRequired", "This frequency type requires a frequency value greater than 0"),
                Map.entry("mds.biz.sampling.pickValueRequired", "This pick rule requires a pick value greater than 0"),
                Map.entry("mds.biz.sampling.stdNotFound", "Bound inspection standard not found: {0}"),
                Map.entry("mds.biz.sampling.paramSetNotFound", "Bound EDC param set not found: {0}"));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.ofEntries(
                Map.entry("lotPriority", "cim_lot_priority"),
                Map.entry("holdType", "cim_hold_type"),
                Map.entry("batchRule", "cim_batch_rule"),
                Map.entry("equipQual", "cim_equipment_qual"),
                Map.entry("samplingPlan", "cim_sampling_plan"));
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.ofEntries(
                Map.entry("lotPriority", MdsPermissions.LOTP_UPDATE),
                Map.entry("holdType", MdsPermissions.HOLD_TYPE_UPDATE),
                Map.entry("batchRule", MdsPermissions.BATCH_RULE_UPDATE),
                Map.entry("equipQual", MdsPermissions.EQUAL_UPDATE),
                Map.entry("samplingPlan", MdsPermissions.SAMPLING_UPDATE));
    }
}
