package com.cim.mds.server.inspection;

import com.cim.mds.server.meta.DictDef;
import com.cim.mds.server.meta.DictDef.ItemDef;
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
 * 检验标准域模块（V33/V44）——本域全部接线（权限种子/角色授权/菜单/译文/
 * 业务文案/编辑锁/字典）的<b>单一事实源</b>。加同类域照此范式：新包 + 一个 Module 类。
 */
@Component
public class InspectionModule implements MdsDomainModule {

    @Override
    public String key() {
        return "inspection";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.INSP_VIEW, "检验标准查看"),
                new PermDef(MdsPermissions.INSP_CREATE, "检验标准新建"),
                new PermDef(MdsPermissions.INSP_UPDATE, "检验标准编辑/检验项维护"),
                new PermDef(MdsPermissions.INSP_DELETE, "检验标准删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.INSP_VIEW, MdsPermissions.INSP_CREATE,
                        MdsPermissions.INSP_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.INSP_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                // 挂「质量与耗材」组（grp.quality 为装配层静态分组）
                new MenuDef("inspectionStds", "grp.quality", MenuType.MENU, "/inspection-stds", "InspectionPage",
                        "mds.nav.inspectionStds", "check", MdsPermissions.INSP_VIEW, 10),
                new MenuDef("btn.inspection.create", "inspectionStds", MenuType.BUTTON, null, null,
                        "mds.nav.inspectionStds.action.create", null, MdsPermissions.INSP_CREATE, 10),
                new MenuDef("btn.inspection.update", "inspectionStds", MenuType.BUTTON, null, null,
                        "mds.nav.inspectionStds.action.update", null, MdsPermissions.INSP_UPDATE, 20),
                new MenuDef("btn.inspection.delete", "inspectionStds", MenuType.BUTTON, null, null,
                        "mds.nav.inspectionStds.action.delete", null, MdsPermissions.INSP_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.inspectionStds", "检验标准", "Inspection standards"),
                new TextDef("mds.nav.inspectionStds.action.create", "检验标准·新建", "Inspection std · create"),
                new TextDef("mds.nav.inspectionStds.action.update", "检验标准·编辑", "Inspection std · update"),
                new TextDef("mds.nav.inspectionStds.action.delete", "检验标准·删除", "Inspection std · delete"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.of(
                "mds.biz.inspection.codeDuplicate", "检验标准编码 {0} 已存在",
                "mds.biz.inspection.notFound", "检验标准不存在: {0}",
                "mds.biz.inspection.dictInvalid", "{0} 取值不在数据字典内: {1}",
                "mds.biz.inspection.itemCodeDuplicate", "检验项编码 {0} 在同一标准内重复");
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.of(
                "mds.biz.inspection.codeDuplicate", "Inspection standard code {0} already exists",
                "mds.biz.inspection.notFound", "Inspection standard not found: {0}",
                "mds.biz.inspection.dictInvalid", "{0} is not in dictionary: {1}",
                "mds.biz.inspection.itemCodeDuplicate",
                "Item code {0} is duplicated within the same standard");
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                // 抽样方案（V33，检验标准头）
                new DictDef("mds.sampling_type", "抽样方案", List.of(
                        new ItemDef("FULL", "全检", 10),
                        new ItemDef("SAMPLING", "抽检", 20),
                        new ItemDef("FIRST_ARTICLE", "首件检验", 30),
                        new ItemDef("PERIODIC", "周期抽检", 40))),
                // AQL 允收水准（V33，GB/T 2828.1 / ANSI/ASQ Z1.4 特殊检验水准常用值）
                new DictDef("mds.aql_level", "AQL 允收水准", List.of(
                        new ItemDef("0.065", "AQL 0.065", 10),
                        new ItemDef("0.10", "AQL 0.10", 20),
                        new ItemDef("0.15", "AQL 0.15", 30),
                        new ItemDef("0.25", "AQL 0.25", 40),
                        new ItemDef("0.40", "AQL 0.40", 50),
                        new ItemDef("0.65", "AQL 0.65", 60),
                        new ItemDef("1.0", "AQL 1.0", 70),
                        new ItemDef("1.5", "AQL 1.5", 80),
                        new ItemDef("2.5", "AQL 2.5", 90))),
                // 缺陷等级（V33，检验项明细）
                new DictDef("mds.defect_level", "缺陷等级", List.of(
                        new ItemDef("CRITICAL", "致命缺陷（CRITICAL）", 10),
                        new ItemDef("MAJOR", "主要缺陷（MAJOR）", 20),
                        new ItemDef("MINOR", "次要缺陷（MINOR）", 30))));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.of("inspectionStd", "cim_inspection_std");
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.of("inspectionStd", MdsPermissions.INSP_UPDATE);
    }
}
