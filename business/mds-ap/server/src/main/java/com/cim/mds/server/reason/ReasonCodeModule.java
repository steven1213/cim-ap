package com.cim.mds.server.reason;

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
 * 原因码域模块（V16/V44）——本域全部接线（权限种子/角色授权/菜单/译文）的
 * <b>单一事实源</b>。码树即主数据，轻量不走编辑锁、无业务文案与字典。
 */
@Component
public class ReasonCodeModule implements MdsDomainModule {

    @Override
    public String key() {
        return "reason";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.REASON_VIEW, "原因码查看"),
                new PermDef(MdsPermissions.REASON_CREATE, "原因码新建"),
                new PermDef(MdsPermissions.REASON_UPDATE, "原因码维护"),
                new PermDef(MdsPermissions.REASON_DELETE, "原因码删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.REASON_VIEW, MdsPermissions.REASON_CREATE,
                        MdsPermissions.REASON_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.REASON_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                // 挂「系统配置」组（grp.system 为装配层静态分组）
                new MenuDef("reasonCodes", "grp.system", MenuType.MENU, "/reason-codes", "ReasonCodePage",
                        "mds.nav.reasonCodes", "list", MdsPermissions.REASON_VIEW, 40),
                new MenuDef("btn.reason.create", "reasonCodes", MenuType.BUTTON, null, null,
                        "mds.nav.reasonCodes.action.create", null, MdsPermissions.REASON_CREATE, 10),
                new MenuDef("btn.reason.save", "reasonCodes", MenuType.BUTTON, null, null,
                        "mds.nav.reasonCodes.action.save", null, MdsPermissions.REASON_UPDATE, 20),
                new MenuDef("btn.reason.delete", "reasonCodes", MenuType.BUTTON, null, null,
                        "mds.nav.reasonCodes.action.delete", null, MdsPermissions.REASON_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.reasonCodes", "原因码", "Reason codes"),
                new TextDef("mds.nav.reasonCodes.action.create", "原因码·新建", "Reason code · create"),
                new TextDef("mds.nav.reasonCodes.action.save", "原因码·维护", "Reason code · save"),
                new TextDef("mds.nav.reasonCodes.action.delete", "原因码·删除", "Reason code · delete"));
    }
}
