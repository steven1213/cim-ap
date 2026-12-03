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
 * 载具规格域模块（V45 域重写）——本域全部接线（权限种子/角色授权/菜单/译文/
 * 业务文案/编辑锁/字典）的<b>单一事实源</b>。
 *
 * <p>V45 口径：规格层归 MDS（本域），逐台实例归 MES（mes_carrier，经
 * {@code mds.carrier.spec.changed} 单向投影）；台账级状态字典 mds.carrier_status
 * 随旧台账废弃——实例状态机是 MES 域内枚举，不再挂 MDS 字典。</p>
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
                new PermDef(MdsPermissions.CARRIER_SPEC_VIEW, "载具规格查看"),
                new PermDef(MdsPermissions.CARRIER_SPEC_CREATE, "载具规格新建"),
                new PermDef(MdsPermissions.CARRIER_SPEC_UPDATE, "载具规格编辑"),
                new PermDef(MdsPermissions.CARRIER_SPEC_DELETE, "载具规格删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.CARRIER_SPEC_VIEW, MdsPermissions.CARRIER_SPEC_CREATE,
                        MdsPermissions.CARRIER_SPEC_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.CARRIER_SPEC_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                // 挂「设备管理」组（grp.equipment 为装配层静态分组；order 60 在存储区 Bank 之后）
                new MenuDef("carrier-specs", "grp.equipment", MenuType.MENU, "/carrier-specs", "CarrierSpecPage",
                        "mds.nav.carrierSpecs", "box", MdsPermissions.CARRIER_SPEC_VIEW, 60),
                new MenuDef("btn.carrierSpec.create", "carrier-specs", MenuType.BUTTON, null, null,
                        "mds.nav.carrierSpecs.action.create", null, MdsPermissions.CARRIER_SPEC_CREATE, 10),
                new MenuDef("btn.carrierSpec.update", "carrier-specs", MenuType.BUTTON, null, null,
                        "mds.nav.carrierSpecs.action.update", null, MdsPermissions.CARRIER_SPEC_UPDATE, 20),
                new MenuDef("btn.carrierSpec.delete", "carrier-specs", MenuType.BUTTON, null, null,
                        "mds.nav.carrierSpecs.action.delete", null, MdsPermissions.CARRIER_SPEC_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.carrierSpecs", "载具规格", "Carrier Specs"),
                new TextDef("mds.nav.carrierSpecs.action.create", "载具规格·新建", "Carrier spec · create"),
                new TextDef("mds.nav.carrierSpecs.action.update", "载具规格·编辑", "Carrier spec · update"),
                new TextDef("mds.nav.carrierSpecs.action.delete", "载具规格·删除", "Carrier spec · delete"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.of(
                "mds.biz.carrierSpec.codeDuplicate", "规格编码 {0} 已存在",
                "mds.biz.carrierSpec.notFound", "载具规格不存在: {0}",
                "mds.biz.carrierSpec.dictInvalid", "{0} 取值不在数据字典内: {1}");
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.of(
                "mds.biz.carrierSpec.codeDuplicate", "Carrier spec code {0} already exists",
                "mds.biz.carrierSpec.notFound", "Carrier spec not found: {0}",
                "mds.biz.carrierSpec.dictInvalid", "{0} is not in dictionary: {1}");
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                // 载具类型（V31，SEMI E87 Carrier 口径）：AMHS 全链物理载体分类；
                // 与设备域 carrier_types 字符串口径同词表（无 FK）
                new DictDef("mds.carrier_type", "载具类型", List.of(
                        new ItemDef("CASSETTE", "花篮（Cassette）", 10),
                        new ItemDef("FOUP", "FOUP（300mm 真空载具）", 20),
                        new ItemDef("RETICLE_BOX", "光罩盒", 30),
                        new ItemDef("WAFER_BOX", "晶圆盒", 40),
                        new ItemDef("OTHER", "其他", 90))));
        // mds.carrier_status 已随 V45 旧台账废弃：实例状态机（AVAILABLE/IN_USE/...）
        // 是 MES mes_carrier 域内枚举，不再挂 MDS 字典。
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.of("carrier_spec", "cim_carrier_spec");
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.of("carrier_spec", MdsPermissions.CARRIER_SPEC_UPDATE);
    }
}
