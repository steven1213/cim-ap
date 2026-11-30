package com.cim.mds.server.namingrule;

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
 * 编码规则域模块（V44）——本域全部接线（权限种子/角色授权/菜单/译文）的
 * <b>单一事实源</b>。规则表轻量不走编辑锁、无业务文案与字典。
 */
@Component
public class NamingRuleModule implements MdsDomainModule {

    @Override
    public String key() {
        return "namingrule";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.NAMING_RULE_VIEW, "编码规则查看"),
                new PermDef(MdsPermissions.NAMING_RULE_CREATE, "编码规则新建"),
                new PermDef(MdsPermissions.NAMING_RULE_UPDATE, "编码规则维护"),
                new PermDef(MdsPermissions.NAMING_RULE_DELETE, "编码规则删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.NAMING_RULE_VIEW, MdsPermissions.NAMING_RULE_CREATE,
                        MdsPermissions.NAMING_RULE_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.NAMING_RULE_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                // 挂「系统配置」组（grp.system 为装配层静态分组）
                new MenuDef("namingRules", "grp.system", MenuType.MENU, "/naming-rules", "NamingRulePage",
                        "mds.nav.namingRules", "hash", MdsPermissions.NAMING_RULE_VIEW, 30),
                new MenuDef("btn.namingRule.create", "namingRules", MenuType.BUTTON, null, null,
                        "mds.nav.namingRules.action.create", null, MdsPermissions.NAMING_RULE_CREATE, 10),
                new MenuDef("btn.namingRule.save", "namingRules", MenuType.BUTTON, null, null,
                        "mds.nav.namingRules.action.save", null, MdsPermissions.NAMING_RULE_UPDATE, 20),
                new MenuDef("btn.namingRule.delete", "namingRules", MenuType.BUTTON, null, null,
                        "mds.nav.namingRules.action.delete", null, MdsPermissions.NAMING_RULE_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.namingRules", "编码规则", "Naming rules"),
                new TextDef("mds.nav.namingRules.action.create", "编码规则·新建", "Naming rule · create"),
                new TextDef("mds.nav.namingRules.action.save", "编码规则·维护", "Naming rule · save"),
                new TextDef("mds.nav.namingRules.action.delete", "编码规则·删除", "Naming rule · delete"));
    }
}
