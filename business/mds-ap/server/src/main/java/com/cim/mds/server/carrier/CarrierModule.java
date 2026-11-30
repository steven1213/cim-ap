package com.cim.mds.server.carrier;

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
 * 载具域模块（V31/V44）——本域全部接线（权限种子/角色授权/菜单/译文/业务文案/
 * 编辑锁/字典）的<b>单一事实源</b>。加同类域照此范式：新包 + 一个 Module 类。
 */
@Component
public class CarrierModule implements MdsDomainModule {

    @Override
    public String key() {
        return "carrier";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.CARRIER_VIEW, "载具查看"),
                new PermDef(MdsPermissions.CARRIER_CREATE, "载具新建"),
                new PermDef(MdsPermissions.CARRIER_UPDATE, "载具编辑"),
                new PermDef(MdsPermissions.CARRIER_DELETE, "载具删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.CARRIER_VIEW, MdsPermissions.CARRIER_CREATE,
                        MdsPermissions.CARRIER_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.CARRIER_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                // 挂「设备管理」组（grp.equipment 为装配层静态分组；order 60 在存储区 Bank 之后）
                new MenuDef("carriers", "grp.equipment", MenuType.MENU, "/carriers", "CarrierPage",
                        "mds.nav.carriers", "box", MdsPermissions.CARRIER_VIEW, 60),
                new MenuDef("btn.carrier.create", "carriers", MenuType.BUTTON, null, null,
                        "mds.nav.carriers.action.create", null, MdsPermissions.CARRIER_CREATE, 10),
                new MenuDef("btn.carrier.update", "carriers", MenuType.BUTTON, null, null,
                        "mds.nav.carriers.action.update", null, MdsPermissions.CARRIER_UPDATE, 20),
                new MenuDef("btn.carrier.delete", "carriers", MenuType.BUTTON, null, null,
                        "mds.nav.carriers.action.delete", null, MdsPermissions.CARRIER_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.carriers", "载具台账", "Carriers"),
                new TextDef("mds.nav.carriers.action.create", "载具·新建", "Carrier · create"),
                new TextDef("mds.nav.carriers.action.update", "载具·编辑", "Carrier · update"),
                new TextDef("mds.nav.carriers.action.delete", "载具·删除", "Carrier · delete"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.of(
                "mds.biz.carrier.codeDuplicate", "载具编码 {0} 已存在",
                "mds.biz.carrier.notFound", "载具不存在: {0}",
                "mds.biz.carrier.equipmentNotFound", "归属设备不存在: {0}",
                "mds.biz.carrier.dictInvalid", "{0} 取值不在数据字典内: {1}");
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.of(
                "mds.biz.carrier.codeDuplicate", "Carrier code {0} already exists",
                "mds.biz.carrier.notFound", "Carrier not found: {0}",
                "mds.biz.carrier.equipmentNotFound", "Home equipment does not exist: {0}",
                "mds.biz.carrier.dictInvalid", "{0} is not in dictionary: {1}");
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                // 载具类型（V31，SEMI E87 Carrier 口径）：AMHS 全链物理载体分类
                new DictDef("mds.carrier_type", "载具类型", List.of(
                        new ItemDef("CASSETTE", "花篮（Cassette）", 10),
                        new ItemDef("FOUP", "FOUP（300mm 真空载具）", 20),
                        new ItemDef("RETICLE_BOX", "光罩盒", 30),
                        new ItemDef("WAFER_BOX", "晶圆盒", 40),
                        new ItemDef("OTHER", "其他", 90))),
                // 载具台账状态（V31）：运行时状态机归 MCS，主数据只存台账级状态
                new DictDef("mds.carrier_status", "载具状态", List.of(
                        new ItemDef("IN_STOCK", "空闲在库", 10),
                        new ItemDef("IN_USE", "使用中", 20),
                        new ItemDef("IN_CLEANING", "清洗中", 30),
                        new ItemDef("MAINTENANCE", "维护中", 40),
                        new ItemDef("SCRAPPED", "报废", 90))));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.of("carrier", "cim_carrier");
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.of("carrier", MdsPermissions.CARRIER_UPDATE);
    }
}
