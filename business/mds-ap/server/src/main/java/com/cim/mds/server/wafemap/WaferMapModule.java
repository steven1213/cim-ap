package com.cim.mds.server.wafemap;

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
 * Wafer Map 模板域模块（V44）——本域全部接线（权限种子/角色授权/菜单/译文/
 * 业务文案/编辑锁）的<b>单一事实源</b>。加同类域照此范式：新包 + 一个 Module 类。
 */
@Component
public class WaferMapModule implements MdsDomainModule {

    @Override
    public String key() {
        return "wafemap";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.WMAP_VIEW, "Wafer Map 模板查看"),
                new PermDef(MdsPermissions.WMAP_CREATE, "Wafer Map 模板新建"),
                new PermDef(MdsPermissions.WMAP_UPDATE, "Wafer Map 模板编辑"),
                new PermDef(MdsPermissions.WMAP_DELETE, "Wafer Map 模板删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.WMAP_VIEW, MdsPermissions.WMAP_CREATE,
                        MdsPermissions.WMAP_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.WMAP_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                new MenuDef("waferMaps", "grp.quality", MenuType.MENU, "/wafer-maps", "WaferMapPage",
                        "mds.nav.waferMaps", "grid", MdsPermissions.WMAP_VIEW, 50),
                new MenuDef("btn.waferMap.create", "waferMaps", MenuType.BUTTON, null, null,
                        "mds.nav.waferMaps.action.create", null, MdsPermissions.WMAP_CREATE, 10),
                new MenuDef("btn.waferMap.update", "waferMaps", MenuType.BUTTON, null, null,
                        "mds.nav.waferMaps.action.update", null, MdsPermissions.WMAP_UPDATE, 20),
                new MenuDef("btn.waferMap.delete", "waferMaps", MenuType.BUTTON, null, null,
                        "mds.nav.waferMaps.action.delete", null, MdsPermissions.WMAP_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.waferMaps", "Wafer Map 模板", "Wafer map templates"),
                new TextDef("mds.nav.waferMaps.action.create", "Map 模板·新建", "Map template · create"),
                new TextDef("mds.nav.waferMaps.action.update", "Map 模板·编辑", "Map template · update"),
                new TextDef("mds.nav.waferMaps.action.delete", "Map 模板·删除", "Map template · delete"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.ofEntries(
                Map.entry("mds.biz.waferMap.codeDuplicate", "Wafer Map 模板编码 {0} 已存在"),
                Map.entry("mds.biz.waferMap.notFound", "Wafer Map 模板不存在: {0}"),
                Map.entry("mds.biz.waferMap.gridInvalid", "die 网格行列数必填且须在 1–256 之间"),
                Map.entry("mds.biz.waferMap.dieSizeInvalid", "die 尺寸（μm）必须为正整数"),
                Map.entry("mds.biz.waferMap.notchInvalid", "边缘方向 {0} 无效（NOTCH/FLAT）"),
                Map.entry("mds.biz.waferMap.originInvalid", "die 原点 {0} 无效（UPPER_LEFT/UPPER_RIGHT/LOWER_LEFT/LOWER_RIGHT）"),
                Map.entry("mds.biz.waferMap.dictInvalid", "晶圆尺寸 {1} 不在字典 {0} 中"));
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.ofEntries(
                Map.entry("mds.biz.waferMap.codeDuplicate", "Wafer map template code {0} already exists"),
                Map.entry("mds.biz.waferMap.notFound", "Wafer map template not found: {0}"),
                Map.entry("mds.biz.waferMap.gridInvalid", "Die grid rows/cols are required and must be within 1-256"),
                Map.entry("mds.biz.waferMap.dieSizeInvalid", "Die size (um) must be a positive integer"),
                Map.entry("mds.biz.waferMap.notchInvalid", "Notch/flat {0} is invalid (NOTCH/FLAT)"),
                Map.entry("mds.biz.waferMap.originInvalid", "Die origin {0} is invalid (UPPER_LEFT/UPPER_RIGHT/LOWER_LEFT/LOWER_RIGHT)"),
                Map.entry("mds.biz.waferMap.dictInvalid", "Wafer size {1} is not in dict {0}"));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.of("waferMap", "cim_wafer_map_template");
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.of("waferMap", MdsPermissions.WMAP_UPDATE);
    }
}
