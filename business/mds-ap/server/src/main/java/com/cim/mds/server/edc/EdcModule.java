package com.cim.mds.server.edc;

import com.cim.mds.server.meta.MdsDomainModule;
import com.cim.mds.server.meta.MenuDef;
import com.cim.mds.server.meta.PermDef;
import com.cim.mds.server.meta.TextDef;
import com.cim.mds.server.security.MdsPermissions;
import com.cim.system.menu.MenuType;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * EDC 工程数采域模块（V28/V44）——本域全部接线（权限种子/菜单/译文/
 * 业务文案/编辑锁）的<b>单一事实源</b>。采集契约静态元数据：参数集 → 报告模板
 * （SVID 显式化）→ 设备映射 → 方案；运行时采集与判定归 MES/SPC/FDC。
 * 无 roleGrants——EDC 码仅超管展开，不授予 operator/viewer（迁移前口径）。
 */
@Component
public class EdcModule implements MdsDomainModule {

    @Override
    public String key() {
        return "edc";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.EDC_SET_VIEW, "EDC 参数集查看"),
                new PermDef(MdsPermissions.EDC_SET_CREATE, "EDC 参数集新建"),
                new PermDef(MdsPermissions.EDC_SET_UPDATE, "EDC 参数集编辑"),
                new PermDef(MdsPermissions.EDC_SET_DELETE, "EDC 参数集删除"),
                new PermDef(MdsPermissions.EDC_TPL_VIEW, "EDC 报告模板查看"),
                new PermDef(MdsPermissions.EDC_TPL_CREATE, "EDC 报告模板新建"),
                new PermDef(MdsPermissions.EDC_TPL_UPDATE, "EDC 报告模板编辑"),
                new PermDef(MdsPermissions.EDC_TPL_DELETE, "EDC 报告模板删除"),
                new PermDef(MdsPermissions.EDC_MAP_VIEW, "EDC 设备映射查看"),
                new PermDef(MdsPermissions.EDC_MAP_CREATE, "EDC 设备映射新建"),
                new PermDef(MdsPermissions.EDC_MAP_UPDATE, "EDC 设备映射编辑"),
                new PermDef(MdsPermissions.EDC_MAP_DELETE, "EDC 设备映射删除"),
                new PermDef(MdsPermissions.EDC_PLAN_VIEW, "EDC 方案查看"),
                new PermDef(MdsPermissions.EDC_PLAN_CREATE, "EDC 方案新建"),
                new PermDef(MdsPermissions.EDC_PLAN_UPDATE, "EDC 方案编辑/生命周期"),
                new PermDef(MdsPermissions.EDC_PLAN_DELETE, "EDC 方案删除"));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // —— EDC 分组（本域独占，随模块走）——
        // 动线 = 参数定义(产品管理组) → 参数集 → 设备接口映射 → EDC 方案
        m.add(new MenuDef("grp.edc", null, MenuType.DIR, null, null, "mds.nav.group.edc", null, null, 32));
        m.add(new MenuDef("edcParamSets", "grp.edc", MenuType.MENU, "/edc/param-sets", "EdcParamSetPage",
                "mds.nav.edcParamSets", "boxes", MdsPermissions.EDC_SET_VIEW, 10));
        m.add(new MenuDef("edcReportTpls", "grp.edc", MenuType.MENU, "/edc/report-tpls", "EdcReportTplPage",
                "mds.nav.edcReportTpls", "file", MdsPermissions.EDC_TPL_VIEW, 15));
        m.add(new MenuDef("edcEquipMaps", "grp.edc", MenuType.MENU, "/edc/equip-maps", "EdcEquipMapPage",
                "mds.nav.edcEquipMaps", "link", MdsPermissions.EDC_MAP_VIEW, 20));
        m.add(new MenuDef("edcPlans", "grp.edc", MenuType.MENU, "/edc/plans", "EdcPlanPage",
                "mds.nav.edcPlans", "sliders", MdsPermissions.EDC_PLAN_VIEW, 30));
        m.add(new MenuDef("btn.edcSet.create", "edcParamSets", MenuType.BUTTON, null, null,
                "mds.nav.edcParamSets.action.create", null, MdsPermissions.EDC_SET_CREATE, 10));
        m.add(new MenuDef("btn.edcSet.import", "edcParamSets", MenuType.BUTTON, null, null,
                "mds.nav.edcParamSets.action.import", null, MdsPermissions.EDC_SET_UPDATE, 20));
        m.add(new MenuDef("btn.edcTpl.create", "edcReportTpls", MenuType.BUTTON, null, null,
                "mds.nav.edcReportTpls.action.create", null, MdsPermissions.EDC_TPL_CREATE, 10));
        m.add(new MenuDef("btn.edcTpl.import", "edcReportTpls", MenuType.BUTTON, null, null,
                "mds.nav.edcReportTpls.action.import", null, MdsPermissions.EDC_TPL_UPDATE, 20));
        m.add(new MenuDef("btn.edcMap.create", "edcEquipMaps", MenuType.BUTTON, null, null,
                "mds.nav.edcEquipMaps.action.create", null, MdsPermissions.EDC_MAP_CREATE, 10));
        m.add(new MenuDef("btn.edcMap.import", "edcEquipMaps", MenuType.BUTTON, null, null,
                "mds.nav.edcEquipMaps.action.import", null, MdsPermissions.EDC_MAP_UPDATE, 20));
        m.add(new MenuDef("btn.edcPlan.create", "edcPlans", MenuType.BUTTON, null, null,
                "mds.nav.edcPlans.action.create", null, MdsPermissions.EDC_PLAN_CREATE, 10));
        m.add(new MenuDef("btn.edcPlan.import", "edcPlans", MenuType.BUTTON, null, null,
                "mds.nav.edcPlans.action.import", null, MdsPermissions.EDC_PLAN_UPDATE, 20));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.group.edc", "数采管理", "Data collection"),
                new TextDef("mds.nav.edcParamSets", "参数集", "Parameter sets"),
                new TextDef("mds.nav.edcReportTpls", "报告模板", "Report templates"),
                new TextDef("mds.nav.edcEquipMaps", "设备接口映射", "Equipment mappings"),
                new TextDef("mds.nav.edcPlans", "EDC 方案", "EDC plans"),
                new TextDef("mds.nav.edcParamSets.action.create", "参数集·新建", "Parameter set · create"),
                new TextDef("mds.nav.edcParamSets.action.import", "参数集·导入", "Parameter set · import"),
                new TextDef("mds.nav.edcReportTpls.action.create", "报告模板·新建", "Report template · create"),
                new TextDef("mds.nav.edcReportTpls.action.import", "报告模板·导入", "Report template · import"),
                new TextDef("mds.nav.edcEquipMaps.action.create", "设备映射·新建", "Equipment mapping · create"),
                new TextDef("mds.nav.edcEquipMaps.action.import", "设备映射·导入", "Equipment mapping · import"),
                new TextDef("mds.nav.edcPlans.action.create", "EDC 方案·新建", "EDC plan · create"),
                new TextDef("mds.nav.edcPlans.action.import", "EDC 方案·导入", "EDC plan · import"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.ofEntries(
                Map.entry("mds.biz.edc.setNotFound", "参数集不存在: {0}"),
                Map.entry("mds.biz.edc.mapNotFound", "设备接口映射不存在: {0}"),
                Map.entry("mds.biz.edc.planLocked", "该记录正在被 {1} 编辑，暂不能修改: {0}"),
                Map.entry("mds.biz.edc.setDuplicate", "参数集编码 {0} 已存在"),
                Map.entry("mds.biz.edc.setReferencedNoDelete", "参数集 {0} 已被 EDC 方案引用，禁止删除（可停用）"),
                Map.entry("mds.biz.edc.mapDuplicate", "机台 {0} 的 CEID {1} 已绑定报告模板 {2}"),
                Map.entry("mds.biz.edc.tplNotFound", "报告模板不存在: {0}"),
                Map.entry("mds.biz.edc.tplDuplicate", "报告模板编码 {0} 已存在"),
                Map.entry("mds.biz.edc.tplReferencedNoDelete", "报告模板 {0} 已被设备接口映射引用，禁止删除（可停用）"),
                Map.entry("mds.biz.edc.tplDisabled", "报告模板 {0} 已停用，不能新建绑定"),
                Map.entry("mds.biz.edc.svidInvalid", "SVID 必须为正整数: {0}"),
                Map.entry("mds.biz.edc.svidDuplicate", "SVID {0} 在模板内重复"),
                Map.entry("mds.biz.edc.planNotFound", "EDC 方案不存在: {0}"),
                Map.entry("mds.biz.edc.opNotFound", "工序不存在: {0}"),
                Map.entry("mds.biz.edc.planDuplicate", "方案族 {0} 版本 V{1} 已存在"),
                Map.entry("mds.biz.edc.planNotEditable", "非 UNFROZEN/DISABLED 方案不可修改: {0}（当前 {1}）"),
                Map.entry("mds.biz.edc.itemsEditableOnlyUnfrozen", "仅 UNFROZEN 方案可维护明细: {0}（当前 {1}）"),
                Map.entry("mds.biz.edc.freezeNeedItems", "方案 {0} 无采集明细，不能冻结"),
                Map.entry("mds.biz.edc.statusForbidden", "方案 {0} 当前状态 {1} 不允许该操作"),
                Map.entry("mds.biz.edc.equipmentNotFound", "映射机台不存在或已停用: {0}"),
                Map.entry("mds.biz.edc.attrNotFound", "参数 {0} 未在参数定义中登记或未启用"),
                Map.entry("mds.biz.edc.attrDuplicate", "参数 {0} 在本明细中重复"),
                Map.entry("mds.biz.edc.intervalRequired", "参数 {0}: sample_rule=BY_TIME 时间隔分钟必填"),
                Map.entry("mds.biz.edc.limitInvalid", "参数 {0}: 规格限非法，同设 LSL/USL 时须 LSL < USL"),
                Map.entry("mds.biz.edc.collectModeInvalid", "参数 {0}: 采集方式非法（AUTO/MANUAL/SEMI）"),
                Map.entry("mds.biz.edc.sampleRuleInvalid", "参数 {0}: 采样规则非法（BY_LOT/BY_WAFER/BY_TIME/BY_EVENT）"),
                Map.entry("mds.biz.edc.oocActionInvalid", "参数 {0}: 越限动作非法（NONE/HOLD/NOTIFY）"),
                Map.entry("mds.biz.edc.channelInvalid", "来源通道非法: {0}（GEM/EDA/FILE）"),
                Map.entry("mds.biz.edc.importTargetInvalid", "导入目标不存在或当前状态不可导入"),
                Map.entry("mds.biz.edc.importKindInvalid", "导入类型非法: {0}"));
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.ofEntries(
                Map.entry("mds.biz.edc.setNotFound", "Parameter set not found: {0}"),
                Map.entry("mds.biz.edc.mapNotFound", "Equipment interface mapping not found: {0}"),
                Map.entry("mds.biz.edc.planLocked", "Record {0} is being edited by {1}"),
                Map.entry("mds.biz.edc.setDuplicate", "Parameter set code {0} already exists"),
                Map.entry("mds.biz.edc.setReferencedNoDelete", "Parameter set {0} is referenced by an EDC plan and cannot be deleted (disable instead)"),
                Map.entry("mds.biz.edc.mapDuplicate", "Mapping CEID {1} to report template {2} already exists on equipment {0}"),
                Map.entry("mds.biz.edc.tplNotFound", "Report template not found: {0}"),
                Map.entry("mds.biz.edc.tplDuplicate", "Report template code {0} already exists"),
                Map.entry("mds.biz.edc.tplReferencedNoDelete", "Report template {0} is referenced by equipment mappings and cannot be deleted (disable instead)"),
                Map.entry("mds.biz.edc.tplDisabled", "Report template {0} is disabled and cannot be bound"),
                Map.entry("mds.biz.edc.svidInvalid", "SVID must be a positive integer: {0}"),
                Map.entry("mds.biz.edc.svidDuplicate", "SVID {0} is duplicated within the template"),
                Map.entry("mds.biz.edc.planNotFound", "EDC plan not found: {0}"),
                Map.entry("mds.biz.edc.opNotFound", "Operation not found: {0}"),
                Map.entry("mds.biz.edc.planDuplicate", "Plan family {0} version V{1} already exists"),
                Map.entry("mds.biz.edc.planNotEditable", "Plan not editable unless UNFROZEN/DISABLED: {0} (current {1})"),
                Map.entry("mds.biz.edc.itemsEditableOnlyUnfrozen", "Only UNFROZEN plans accept item edits: {0} (current {1})"),
                Map.entry("mds.biz.edc.freezeNeedItems", "Plan {0} has no collection items and cannot be frozen"),
                Map.entry("mds.biz.edc.statusForbidden", "Operation not allowed for plan {0} in status {1}"),
                Map.entry("mds.biz.edc.equipmentNotFound", "Mapped equipment not found or disabled: {0}"),
                Map.entry("mds.biz.edc.attrNotFound", "Parameter {0} is not registered or not enabled in the parameter dictionary"),
                Map.entry("mds.biz.edc.attrDuplicate", "Parameter {0} is duplicated in this detail list"),
                Map.entry("mds.biz.edc.intervalRequired", "Parameter {0}: interval minutes is required when sample_rule=BY_TIME"),
                Map.entry("mds.biz.edc.limitInvalid", "Parameter {0}: invalid spec limits, LSL must be less than USL when both set"),
                Map.entry("mds.biz.edc.collectModeInvalid", "Parameter {0}: invalid collect mode (AUTO/MANUAL/SEMI)"),
                Map.entry("mds.biz.edc.sampleRuleInvalid", "Parameter {0}: invalid sample rule (BY_LOT/BY_WAFER/BY_TIME/BY_EVENT)"),
                Map.entry("mds.biz.edc.oocActionInvalid", "Parameter {0}: invalid OOC action (NONE/HOLD/NOTIFY)"),
                Map.entry("mds.biz.edc.channelInvalid", "Invalid source channel: {0} (GEM/EDA/FILE)"),
                Map.entry("mds.biz.edc.importTargetInvalid", "Import target not found or not editable in current status"),
                Map.entry("mds.biz.edc.importKindInvalid", "Invalid import kind: {0}"));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.ofEntries(
                Map.entry("edcSet", "cim_edc_param_set"),
                Map.entry("edcReportTpl", "cim_edc_report_tpl"),
                Map.entry("edcPlan", "cim_edc_plan"));
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.ofEntries(
                Map.entry("edcSet", MdsPermissions.EDC_SET_UPDATE),
                Map.entry("edcReportTpl", MdsPermissions.EDC_TPL_UPDATE),
                Map.entry("edcPlan", MdsPermissions.EDC_PLAN_UPDATE));
    }
}
