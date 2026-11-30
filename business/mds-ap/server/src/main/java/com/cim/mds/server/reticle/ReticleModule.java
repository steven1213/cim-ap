package com.cim.mds.server.reticle;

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
 * 光罩域模块（V32/V35/V44）——本域全部接线（权限种子/角色授权/菜单/译文/
 * 业务文案/编辑锁）的<b>单一事实源</b>。加同类域照此范式：新包 + 一个 Module 类。
 */
@Component
public class ReticleModule implements MdsDomainModule {

    @Override
    public String key() {
        return "reticle";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.RETICLE_VIEW, "光罩查看"),
                new PermDef(MdsPermissions.RETICLE_CREATE, "光罩新建"),
                new PermDef(MdsPermissions.RETICLE_UPDATE, "光罩编辑"),
                new PermDef(MdsPermissions.RETICLE_DELETE, "光罩删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.RETICLE_VIEW, MdsPermissions.RETICLE_CREATE,
                        MdsPermissions.RETICLE_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.RETICLE_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                // 引导链第 4 步（建产品 → 定义字典 → 登记光罩 → 建工序），order 26 与动线一致
                new MenuDef("reticles", "grp.product", MenuType.MENU, "/reticles", "ReticlePage",
                        "mds.nav.reticles", "grid", MdsPermissions.RETICLE_VIEW, 26),
                new MenuDef("btn.reticle.create", "reticles", MenuType.BUTTON, null, null,
                        "mds.nav.reticles.action.create", null, MdsPermissions.RETICLE_CREATE, 10),
                new MenuDef("btn.reticle.update", "reticles", MenuType.BUTTON, null, null,
                        "mds.nav.reticles.action.update", null, MdsPermissions.RETICLE_UPDATE, 20),
                new MenuDef("btn.reticle.delete", "reticles", MenuType.BUTTON, null, null,
                        "mds.nav.reticles.action.delete", null, MdsPermissions.RETICLE_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.reticles", "光罩管理", "Reticles"),
                new TextDef("mds.nav.reticles.action.create", "光罩·新建", "Reticle · create"),
                new TextDef("mds.nav.reticles.action.update", "光罩·编辑", "Reticle · update"),
                new TextDef("mds.nav.reticles.action.delete", "光罩·删除", "Reticle · delete"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.of(
                "mds.biz.reticle.codeDuplicate", "光罩编码 {0} 已存在",
                "mds.biz.reticle.notFound", "光罩不存在: {0}",
                "mds.biz.reticle.equipmentNotFound", "存放设备不存在: {0}",
                "mds.biz.reticle.dictInvalid", "{0} 取值不在数据字典内: {1}",
                "mds.biz.reticle.referencedNoDelete", "光罩 {0} 已被工序或流程步骤引用，禁止删除");
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.of(
                "mds.biz.reticle.codeDuplicate", "Reticle code {0} already exists",
                "mds.biz.reticle.notFound", "Reticle not found: {0}",
                "mds.biz.reticle.equipmentNotFound", "Home equipment does not exist: {0}",
                "mds.biz.reticle.dictInvalid", "{0} is not in dictionary: {1}",
                "mds.biz.reticle.referencedNoDelete",
                "Reticle {0} is referenced by operations or flow steps and cannot be deleted");
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                // 光罩版尺寸（V35：曝光机兼容性判断依据；6 寸线常用 5/6 寸版，12 寸线 6/9 寸版）
                new DictDef("mds.reticle_plate_size", "光罩版尺寸", List.of(
                        new ItemDef("5", "5 英寸版", 10),
                        new ItemDef("6", "6 英寸版", 20),
                        new ItemDef("9", "9 英寸版", 30))),
                // 光罩状态（V32）：寿命双轨（次数/有效期），判定归运行域
                new DictDef("mds.reticle_status", "光罩状态", List.of(
                        new ItemDef("IN_STOCK", "在库", 10),
                        new ItemDef("ACTIVE", "在用", 20),
                        new ItemDef("DAMAGED", "损伤", 30),
                        new ItemDef("EXPIRED", "过期", 40),
                        new ItemDef("SCRAPPED", "报废", 90))));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.of("reticle", "cim_reticle");
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.of("reticle", MdsPermissions.RETICLE_UPDATE);
    }
}
