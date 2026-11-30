package com.cim.mds.server.statemodel;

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
 * 状态模型域模块（SEMI E30/V44）——本域全部接线（权限种子/角色授权/菜单/译文）的
 * <b>单一事实源</b>。模型/状态/矩阵均可页面维护，规则表轻量不走编辑锁、无业务文案与字典。
 */
@Component
public class StateModelModule implements MdsDomainModule {

    @Override
    public String key() {
        return "statemodel";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.STATE_MODEL_VIEW, "状态模型查看"),
                new PermDef(MdsPermissions.STATE_MODEL_CREATE, "状态模型新建"),
                new PermDef(MdsPermissions.STATE_MODEL_UPDATE, "状态模型维护"),
                new PermDef(MdsPermissions.STATE_MODEL_DELETE, "状态模型删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(MdsPermissions.STATE_MODEL_VIEW, MdsPermissions.STATE_MODEL_CREATE,
                        MdsPermissions.STATE_MODEL_UPDATE),
                MdsRoles.VIEWER, List.of(MdsPermissions.STATE_MODEL_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        return List.of(
                // 挂「系统配置」组（grp.system 为装配层静态分组）
                new MenuDef("stateModels", "grp.system", MenuType.MENU, "/state-models", "StateModelPage",
                        "mds.nav.stateModels", "check", MdsPermissions.STATE_MODEL_VIEW, 20),
                new MenuDef("btn.stateModel.create", "stateModels", MenuType.BUTTON, null, null,
                        "mds.nav.stateModels.action.create", null, MdsPermissions.STATE_MODEL_CREATE, 10),
                new MenuDef("btn.stateModel.save", "stateModels", MenuType.BUTTON, null, null,
                        "mds.nav.stateModels.action.save", null, MdsPermissions.STATE_MODEL_UPDATE, 20),
                new MenuDef("btn.stateModel.delete", "stateModels", MenuType.BUTTON, null, null,
                        "mds.nav.stateModels.action.delete", null, MdsPermissions.STATE_MODEL_DELETE, 30));
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.stateModels", "状态模型", "State models"),
                new TextDef("mds.nav.stateModels.action.create", "状态模型·新建", "State model · create"),
                new TextDef("mds.nav.stateModels.action.save", "状态模型·维护", "State model · save"),
                new TextDef("mds.nav.stateModels.action.delete", "状态模型·删除", "State model · delete"));
    }
}
