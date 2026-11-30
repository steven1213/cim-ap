package com.cim.mds.server.site;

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
 * 场地主数据域模块（V44）——本域全部接线（权限种子/角色授权/菜单/译文/业务文案/
 * 编辑锁/字典）的<b>单一事实源</b>。覆盖 Site→Fab→Area→Bay→Stage 五层拓扑、
 * 制程技术与产品主数据（technology/product 与五层同包同域）。
 */
@Component
public class SiteModule implements MdsDomainModule {

    @Override
    public String key() {
        return "site";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.SITE_VIEW, "厂区查看"),
                new PermDef(MdsPermissions.SITE_CREATE, "厂区新建"),
                new PermDef(MdsPermissions.SITE_UPDATE, "厂区编辑"),
                new PermDef(MdsPermissions.SITE_DELETE, "厂区删除"),
                new PermDef(MdsPermissions.FAB_VIEW, "晶圆厂查看"),
                new PermDef(MdsPermissions.FAB_CREATE, "晶圆厂新建"),
                new PermDef(MdsPermissions.FAB_UPDATE, "晶圆厂编辑"),
                new PermDef(MdsPermissions.FAB_DELETE, "晶圆厂删除"),
                new PermDef(MdsPermissions.AREA_VIEW, "Area 查看"),
                new PermDef(MdsPermissions.AREA_CREATE, "Area 新建"),
                new PermDef(MdsPermissions.AREA_UPDATE, "Area 编辑"),
                new PermDef(MdsPermissions.AREA_DELETE, "Area 删除"),
                new PermDef(MdsPermissions.BAY_VIEW, "Bay 查看"),
                new PermDef(MdsPermissions.BAY_CREATE, "Bay 新建"),
                new PermDef(MdsPermissions.BAY_UPDATE, "Bay 编辑"),
                new PermDef(MdsPermissions.BAY_DELETE, "Bay 删除"),
                new PermDef(MdsPermissions.STAGE_VIEW, "Stage 查看"),
                new PermDef(MdsPermissions.STAGE_CREATE, "Stage 新建"),
                new PermDef(MdsPermissions.STAGE_UPDATE, "Stage 编辑"),
                new PermDef(MdsPermissions.STAGE_DELETE, "Stage 删除"),
                new PermDef(MdsPermissions.TECH_VIEW, "制程技术查看"),
                new PermDef(MdsPermissions.TECH_CREATE, "制程技术新建"),
                new PermDef(MdsPermissions.TECH_UPDATE, "制程技术编辑"),
                new PermDef(MdsPermissions.TECH_DELETE, "制程技术删除"),
                new PermDef(MdsPermissions.PRODUCT_VIEW, "产品查看"),
                new PermDef(MdsPermissions.PRODUCT_CREATE, "产品新建"),
                new PermDef(MdsPermissions.PRODUCT_UPDATE, "产品编辑"),
                new PermDef(MdsPermissions.PRODUCT_DELETE, "产品删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(
                        MdsPermissions.SITE_VIEW, MdsPermissions.SITE_CREATE, MdsPermissions.SITE_UPDATE,
                        MdsPermissions.FAB_VIEW, MdsPermissions.FAB_CREATE, MdsPermissions.FAB_UPDATE,
                        MdsPermissions.AREA_VIEW, MdsPermissions.AREA_CREATE, MdsPermissions.AREA_UPDATE,
                        MdsPermissions.BAY_VIEW, MdsPermissions.BAY_CREATE, MdsPermissions.BAY_UPDATE,
                        MdsPermissions.STAGE_VIEW, MdsPermissions.STAGE_CREATE, MdsPermissions.STAGE_UPDATE,
                        MdsPermissions.TECH_VIEW, MdsPermissions.TECH_CREATE, MdsPermissions.TECH_UPDATE,
                        MdsPermissions.PRODUCT_VIEW, MdsPermissions.PRODUCT_CREATE, MdsPermissions.PRODUCT_UPDATE),
                MdsRoles.VIEWER, List.of(
                        MdsPermissions.SITE_VIEW, MdsPermissions.FAB_VIEW, MdsPermissions.AREA_VIEW,
                        MdsPermissions.BAY_VIEW, MdsPermissions.STAGE_VIEW, MdsPermissions.TECH_VIEW,
                        MdsPermissions.PRODUCT_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // —— 场地主数据分组（本域独占，随模块走）——
        m.add(new MenuDef("grp.site", null, MenuType.DIR, null, null, "mds.nav.group.site", null, null, 20));
        // 2026-11-13 收敛为一页「位置拓扑」（左树右详情），原 sites/fabs/areas 三菜单退场
        m.add(new MenuDef("topology", "grp.site", MenuType.MENU, "/topology", "TopologyPage",
                "mds.nav.topology", "tree", MdsPermissions.SITE_VIEW, 10));
        // 按钮节点：供授权界面按动作细分（前端菜单不渲染 BUTTON）
        // i18n 码须全库唯一，单菜单下五层动作显式命名 {layer}.{action}
        m.add(new MenuDef("btn.site.create", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.site.create", null, MdsPermissions.SITE_CREATE, 10));
        m.add(new MenuDef("btn.site.update", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.site.update", null, MdsPermissions.SITE_UPDATE, 20));
        m.add(new MenuDef("btn.site.delete", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.site.delete", null, MdsPermissions.SITE_DELETE, 30));
        m.add(new MenuDef("btn.fab.create", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.fab.create", null, MdsPermissions.FAB_CREATE, 40));
        m.add(new MenuDef("btn.fab.update", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.fab.update", null, MdsPermissions.FAB_UPDATE, 50));
        m.add(new MenuDef("btn.fab.delete", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.fab.delete", null, MdsPermissions.FAB_DELETE, 60));
        m.add(new MenuDef("btn.area.create", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.area.create", null, MdsPermissions.AREA_CREATE, 70));
        m.add(new MenuDef("btn.area.update", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.area.update", null, MdsPermissions.AREA_UPDATE, 80));
        m.add(new MenuDef("btn.area.delete", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.area.delete", null, MdsPermissions.AREA_DELETE, 90));
        m.add(new MenuDef("btn.bay.create", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.bay.create", null, MdsPermissions.BAY_CREATE, 100));
        m.add(new MenuDef("btn.bay.update", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.bay.update", null, MdsPermissions.BAY_UPDATE, 110));
        m.add(new MenuDef("btn.bay.delete", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.bay.delete", null, MdsPermissions.BAY_DELETE, 120));
        m.add(new MenuDef("btn.stage.create", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.stage.create", null, MdsPermissions.STAGE_CREATE, 130));
        m.add(new MenuDef("btn.stage.update", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.stage.update", null, MdsPermissions.STAGE_UPDATE, 140));
        m.add(new MenuDef("btn.stage.delete", "topology", MenuType.BUTTON, null, null,
                "mds.nav.topology.action.stage.delete", null, MdsPermissions.STAGE_DELETE, 150));
        // —— 产品管理组入口（grp.product 为装配层静态分组；动线序：制程技术 → 产品）——
        m.add(new MenuDef("technology", "grp.product", MenuType.MENU, "/technologies", "TechnologyPage",
                "mds.nav.technology", "sliders", MdsPermissions.TECH_VIEW, 10));
        m.add(new MenuDef("btn.technology.create", "technology", MenuType.BUTTON, null, null,
                "mds.nav.technology.action.create", null, MdsPermissions.TECH_CREATE, 10));
        m.add(new MenuDef("btn.technology.update", "technology", MenuType.BUTTON, null, null,
                "mds.nav.technology.action.update", null, MdsPermissions.TECH_UPDATE, 20));
        m.add(new MenuDef("btn.technology.delete", "technology", MenuType.BUTTON, null, null,
                "mds.nav.technology.action.delete", null, MdsPermissions.TECH_DELETE, 30));
        m.add(new MenuDef("products", "grp.product", MenuType.MENU, "/products", "ProductPage",
                "mds.nav.products", "flask", MdsPermissions.PRODUCT_VIEW, 20));
        m.add(new MenuDef("btn.product.create", "products", MenuType.BUTTON, null, null,
                "mds.nav.products.action.create", null, MdsPermissions.PRODUCT_CREATE, 10));
        m.add(new MenuDef("btn.product.update", "products", MenuType.BUTTON, null, null,
                "mds.nav.products.action.update", null, MdsPermissions.PRODUCT_UPDATE, 20));
        m.add(new MenuDef("btn.product.delete", "products", MenuType.BUTTON, null, null,
                "mds.nav.products.action.delete", null, MdsPermissions.PRODUCT_DELETE, 30));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        List<TextDef> t = new java.util.ArrayList<>();
        t.add(new TextDef("mds.nav.group.site", "场地主数据", "Site master data"));
        t.add(new TextDef("mds.nav.topology", "位置拓扑", "Locations"));
        t.add(new TextDef("mds.nav.topology.action.site.create", "厂区·新建", "Site · create"));
        t.add(new TextDef("mds.nav.topology.action.site.update", "厂区·编辑", "Site · update"));
        t.add(new TextDef("mds.nav.topology.action.site.delete", "厂区·删除", "Site · delete"));
        t.add(new TextDef("mds.nav.topology.action.fab.create", "Fab·新建", "Fab · create"));
        t.add(new TextDef("mds.nav.topology.action.fab.update", "Fab·编辑", "Fab · update"));
        t.add(new TextDef("mds.nav.topology.action.fab.delete", "Fab·删除", "Fab · delete"));
        t.add(new TextDef("mds.nav.topology.action.area.create", "区域·新建", "Area · create"));
        t.add(new TextDef("mds.nav.topology.action.area.update", "区域·编辑", "Area · update"));
        t.add(new TextDef("mds.nav.topology.action.area.delete", "区域·删除", "Area · delete"));
        t.add(new TextDef("mds.nav.topology.action.bay.create", "Bay·新建", "Bay · create"));
        t.add(new TextDef("mds.nav.topology.action.bay.update", "Bay·编辑", "Bay · update"));
        t.add(new TextDef("mds.nav.topology.action.bay.delete", "Bay·删除", "Bay · delete"));
        t.add(new TextDef("mds.nav.topology.action.stage.create", "Stage·新建", "Stage · create"));
        t.add(new TextDef("mds.nav.topology.action.stage.update", "Stage·编辑", "Stage · update"));
        t.add(new TextDef("mds.nav.topology.action.stage.delete", "Stage·删除", "Stage · delete"));
        t.add(new TextDef("mds.nav.technology", "制程技术", "Technologies"));
        t.add(new TextDef("mds.nav.technology.action.create", "制程技术·新建", "Technology · create"));
        t.add(new TextDef("mds.nav.technology.action.update", "制程技术·编辑", "Technology · update"));
        t.add(new TextDef("mds.nav.technology.action.delete", "制程技术·删除", "Technology · delete"));
        t.add(new TextDef("mds.nav.products", "产品", "Products"));
        t.add(new TextDef("mds.nav.products.action.create", "产品·新建", "Product · create"));
        t.add(new TextDef("mds.nav.products.action.update", "产品·编辑", "Product · update"));
        t.add(new TextDef("mds.nav.products.action.delete", "产品·删除", "Product · delete"));
        return t;
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.of(
                // 位置（Area，V36 Hold Setting）
                "mds.biz.dept.notFound", "部门编码不在组织架构中: {0}",
                "mds.biz.dept.directoryDown", "部门目录服务不可达，暂不能保存部门引用: {0}");
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.of(
                "mds.biz.dept.notFound", "Department code not found in organization: {0}",
                "mds.biz.dept.directoryDown", "Department directory is unreachable, cannot save department reference now: {0}");
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                new DictDef("mds.substrate_type", "衬底材料", List.of(
                        new ItemDef("P_SUB", "P 型衬底", 10),
                        new ItemDef("N_SUB", "N 型衬底", 20),
                        new ItemDef("EPI", "外延片", 30),
                        new ItemDef("SOI", "SOI 片", 40),
                        new ItemDef("SAPPHIRE", "蓝宝石", 50),
                        new ItemDef("OTHER", "其他", 90))),
                // 晶圆尺寸（V35 多尺寸厂口径：英寸数字串，产品/载具/光罩/能力资格同词表）
                new DictDef("mds.wafer_size", "晶圆尺寸", List.of(
                        new ItemDef("6", "6 英寸", 10),
                        new ItemDef("8", "8 英寸", 20),
                        new ItemDef("12", "12 英寸", 30))),
                new DictDef("mds.product_group", "产品分组", List.of(
                        new ItemDef("CIS", "CIS（图像传感器）", 10),
                        new ItemDef("PMIC", "PMIC（电源管理）", 20),
                        new ItemDef("LOGIC", "逻辑", 30),
                        new ItemDef("MEMS", "MEMS（传感器）", 40),
                        new ItemDef("NPW", "陪片", 50),
                        new ItemDef("OTHER", "其他", 90))));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.ofEntries(
                Map.entry("site", "cim_site"),
                Map.entry("fab", "cim_fab"),
                Map.entry("area", "cim_area"),
                Map.entry("areaGroup", "cim_area_group"),
                Map.entry("bay", "cim_bay"),
                Map.entry("stage", "cim_stage"),
                Map.entry("technology", "cim_technology"),
                Map.entry("product", "cim_product"));
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.ofEntries(
                Map.entry("site", MdsPermissions.SITE_UPDATE),
                Map.entry("fab", MdsPermissions.FAB_UPDATE),
                Map.entry("area", MdsPermissions.AREA_UPDATE),
                Map.entry("areaGroup", MdsPermissions.AREA_UPDATE),
                Map.entry("bay", MdsPermissions.BAY_UPDATE),
                Map.entry("stage", MdsPermissions.STAGE_UPDATE),
                Map.entry("technology", MdsPermissions.TECH_UPDATE),
                Map.entry("product", MdsPermissions.PRODUCT_UPDATE));
    }
}
