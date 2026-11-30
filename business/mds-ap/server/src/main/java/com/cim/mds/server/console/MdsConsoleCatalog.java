package com.cim.mds.server.console;

import com.cim.mds.server.meta.MenuDef;
import com.cim.mds.server.meta.MdsRoles;
import com.cim.mds.server.meta.PermDef;
import com.cim.mds.server.meta.RoleDef;
import com.cim.mds.server.meta.TextDef;
import com.cim.mds.server.security.MdsPermissions;
import com.cim.system.menu.MenuType;
import com.cim.system.support.PermissionCodes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MDS 控制台目录（菜单树 / 权限码 / 角色 / 译文）——<b>平台级静态部分</b>的种子源。
 *
 * <p>把「控制台长什么样、有哪些页面、要什么权限、各语言怎么显示」集中在此，由
 * {@link MdsConsoleSeedService} 幂等写入本 ap 的库；改菜单/权限/文案只改本文件，
 * <b>不再改前端代码</b>。与 {@code RmsConsoleCatalog} / {@code IamConsoleCatalog} 同构。</p>
 *
 * <p><b>域模块（R1 SPI）</b>：业务域已全部模块化迁移（各自的 {@code XxModule}，
 * {@link com.cim.mds.server.meta.MdsDomainModule}），不在本文件——
 * 本文件只剩平台级静态部分（概览页、静态分组目录、数据字典/菜单/角色/权限/多语言
 * 等平台管理页）。域模块的贡献由种子服务经 Spring 收集合并；新加域走 Module 而非本文件。</p>
 *
 * <p>与 {@code cim-system} 约定一致：菜单节点只存 {@code i18n_code}，<b>不存中文字面量</b>；
 * 文案在 {@code sys_i18n} 里按语言给（命名空间 {@code mds.*}，与前端内置包对齐）。</p>
 */
public final class MdsConsoleCatalog {

    private MdsConsoleCatalog() {}

    // ================================================================ 菜单树

    /**
     * 菜单定义。
     *
     * @param key       逻辑键（供父子引用与幂等定位；不落库）
     * @param parentKey 父节点逻辑键（{@code null} 为顶级）
     * @param type      {@code DIR} 目录 / {@code MENU} 菜单 / {@code BUTTON} 按钮
     * @param path      前端路由（{@code DIR}/{@code BUTTON} 为 {@code null}）
     * @param component 前端组件标识（供动态路由映射）
     * @param i18nCode  名称 i18n 键（<b>幂等自然键</b>，全库唯一）
     * @param icon      图标标识（前端图标注册表的键）
     * @param permCode  关联权限码（{@code BUTTON} 必填；{@code MENU} 可空）
     * @param sortNo    同级排序
     */
    /** MDS 控制台菜单树（父先于子；顺序即种子写入顺序）。 */
    public static List<MenuDef> menus() {
        List<MenuDef> m = new ArrayList<>();
        // —— 概览（不绑权限：登录后的落脚页）——
        m.add(menu("overview", null, "/", "DashboardPage", "mds.nav.dashboard", "gauge", null, 10));
        // 场地主数据（五层拓扑/制程技术/产品）已迁 SiteModule；质量与耗材已迁 ConsumableModule

        // —— 产品管理（菜单 order = 用户操作动线序）：流程域十页已随 FlowModule 迁出；
        //    grp.product 为静态分组（各域模块菜单挂此组）——
        // 制程技术/产品两菜单已随 SiteModule 迁出；grp.product 为静态分组
        m.add(dir("grp.product", "mds.nav.group.product", 30));
        // EDC 数采已迁 EdcModule；设备管理已迁 EquipmentModule；质量与耗材已迁 ConsumableModule；
        // WIP 规则已迁 WipRuleModule

        // —— 设备管理分组（静态：设备模块与载具等其它域模块菜单共同挂此组）——
        m.add(dir("grp.equipment", "mds.nav.group.equipment", 35));

        // —— 数据字典（平台 sys_dict，系统级参照数据；挂「系统管理」组，与业务域分组分开）——
        // 权限码沿用平台 sys:dict:*（@PreAuthorize 在 cim-system 的字典服务上，另立编码只会 403）
        // 班组排班（V17–V19）已迁 ShiftModule；动态查询/视图引擎（V39）已迁 DynamicQueryModule

        m.add(dir("grp.system", "mds.nav.group.system", 40));
        m.add(menu("dicts", "grp.system", "/dicts", "DictPage",
                "mds.nav.dicts", "list", PermissionCodes.DICT_LIST, 10));
        m.add(button("btn.dict.save", "dicts", "mds.nav.dicts.action.save",
                PermissionCodes.DICT_SAVE, 10));
        m.add(button("btn.dict.delete", "dicts", "mds.nav.dicts.action.delete",
                PermissionCodes.DICT_REMOVE, 20));

        // —— 状态模型（迁 StateModelModule）/ 编码规则（迁 NamingRuleModule）/
        //    原因码（迁 ReasonCodeModule）：域模块经 SPI 并入，本文件不再持有 ——

        // —— 菜单管理（sys_menu 在线维护 + 角色授权联动；平台权限码，端点来自 cim-system）——
        m.add(menu("menuAdmin", "grp.system", "/menus", "MenusAdminPage",
                "mds.nav.menus", "layers", MdsPermissions.SYS_MENU_LIST, 60));
        m.add(button("btn.menu.save", "menuAdmin", "mds.nav.menus.action.save",
                MdsPermissions.SYS_MENU_SAVE, 10));
        m.add(button("btn.menu.delete", "menuAdmin", "mds.nav.menus.action.delete",
                MdsPermissions.SYS_MENU_REMOVE, 20));
        m.add(button("btn.menu.grant", "menuAdmin", "mds.nav.menus.action.grant",
                MdsPermissions.SYS_ROLE_GRANT, 30));

        // —— 系统配置组其余五页（六页共享组件 @cim/admin；菜单/权限/角色/多语言走平台端点，
        //    组织/人员只读——主数据在 IAM，经本系统代理取目录 API）——
        m.add(menu("permissionsAdmin", "grp.system", "/permissions", "PermissionsAdminPage",
                "mds.nav.permissions", "shield", MdsPermissions.SYS_PERM_LIST, 61));
        m.add(button("btn.permission.save", "permissionsAdmin", "mds.nav.permissions.action.save",
                MdsPermissions.SYS_PERM_SAVE, 10));
        m.add(button("btn.permission.delete", "permissionsAdmin", "mds.nav.permissions.action.delete",
                MdsPermissions.SYS_PERM_REMOVE, 20));

        m.add(menu("rolesAdmin", "grp.system", "/roles-admin", "RolesAdminPage",
                "mds.nav.rolesAdmin", "users", MdsPermissions.SYS_ROLE_LIST, 62));
        m.add(button("btn.role.save", "rolesAdmin", "mds.nav.rolesAdmin.action.save",
                MdsPermissions.SYS_ROLE_SAVE, 10));
        m.add(button("btn.role.delete", "rolesAdmin", "mds.nav.rolesAdmin.action.delete",
                MdsPermissions.SYS_ROLE_REMOVE, 20));
        m.add(button("btn.role.grant", "rolesAdmin", "mds.nav.rolesAdmin.action.grant",
                MdsPermissions.SYS_ROLE_GRANT, 30));

        m.add(menu("i18nAdmin", "grp.system", "/i18n", "I18nAdminPage",
                "mds.nav.i18n", "check", MdsPermissions.SYS_I18N_LIST, 63));
        m.add(button("btn.i18n.save", "i18nAdmin", "mds.nav.i18n.action.save",
                MdsPermissions.SYS_I18N_SAVE, 10));
        m.add(button("btn.i18n.delete", "i18nAdmin", "mds.nav.i18n.action.delete",
                MdsPermissions.SYS_I18N_REMOVE, 20));
        m.add(button("btn.i18n.locale", "i18nAdmin", "mds.nav.i18n.action.locale",
                MdsPermissions.SYS_I18N_LOCALE, 30));

        // 组织/人员：只读（无 BUTTON 节点），入口码 mds:org:view / mds:user:view
        m.add(menu("orgs", "grp.system", "/orgs", "OrgPage",
                "mds.nav.orgs", "tree", MdsPermissions.ORG_VIEW, 64));
        m.add(menu("users", "grp.system", "/users", "UsersPage",
                "mds.nav.users", "user", MdsPermissions.USER_VIEW, 65));
        return m;
    }

    private static MenuDef menu(String key, String parentKey, String path, String component,
                                String i18nCode, String icon, String permCode, int sortNo) {
        return new MenuDef(key, parentKey, MenuType.MENU, path, component, i18nCode, icon, permCode, sortNo);
    }

    private static MenuDef dir(String key, String i18nCode, int sortNo) {
        return new MenuDef(key, null, MenuType.DIR, null, null, i18nCode, null, null, sortNo);
    }

    /** 按钮节点：单菜单承载五层动作，i18n 码显式传入（sys_menu.i18n_code 全库唯一）。 */
    private static MenuDef button(String key, String parentKey, String i18nCode, String permCode, int sortNo) {
        return new MenuDef(key, parentKey, MenuType.BUTTON, null, null, i18nCode, null, permCode, sortNo);
    }

    // ================================================================ 权限

    /** 权限码目录（code 与 {@link MdsPermissions} 对齐）。 */

    /** MDS 权限码目录（平台级静态部分；业务域码已随各域 XxModule 迁出——含流程域 FlowModule）。 */
    public static List<PermDef> permissions() {
        List<PermDef> p = new ArrayList<>();
        // 数据字典（平台域，码源 cim-system PermissionCodes）
        p.add(new PermDef(PermissionCodes.DICT_LIST, "数据字典查看"));
        p.add(new PermDef(PermissionCodes.DICT_SAVE, "数据字典维护"));
        p.add(new PermDef(PermissionCodes.DICT_REMOVE, "数据字典删除"));
        // 菜单管理（平台域：sys_menu 在线维护 + 角色授权联动 + 译文改名）
        p.add(new PermDef(MdsPermissions.SYS_MENU_LIST, "菜单查看"));
        p.add(new PermDef(MdsPermissions.SYS_MENU_SAVE, "菜单维护"));
        p.add(new PermDef(MdsPermissions.SYS_MENU_REMOVE, "菜单删除"));
        p.add(new PermDef(MdsPermissions.SYS_ROLE_LIST, "角色查看"));
        p.add(new PermDef(MdsPermissions.SYS_ROLE_SAVE, "角色维护"));
        p.add(new PermDef(MdsPermissions.SYS_ROLE_REMOVE, "角色删除"));
        p.add(new PermDef(MdsPermissions.SYS_ROLE_GRANT, "角色授权"));
        p.add(new PermDef(MdsPermissions.SYS_PERM_LIST, "权限查看"));
        p.add(new PermDef(MdsPermissions.SYS_PERM_SAVE, "权限维护"));
        p.add(new PermDef(MdsPermissions.SYS_PERM_REMOVE, "权限删除"));
        p.add(new PermDef(MdsPermissions.SYS_I18N_LIST, "译文查看"));
        p.add(new PermDef(MdsPermissions.SYS_I18N_SAVE, "译文维护"));
        p.add(new PermDef(MdsPermissions.SYS_I18N_REMOVE, "译文删除"));
        p.add(new PermDef(MdsPermissions.SYS_I18N_LOCALE, "语言目录维护"));
        // 组织/人员目录（平台域只读）
        p.add(new PermDef(MdsPermissions.ORG_VIEW, "组织目录查看（只读，主数据在 IAM）"));
        p.add(new PermDef(MdsPermissions.USER_VIEW, "人员目录查看（只读，主数据在 IAM）"));
        return p;
    }

    // ================================================================ 角色

    /**
     * 角色定义。
     *
     * @param code      角色码
     * @param name      显示名
     * @param superRole 是否超管（平台侧会把超管展开为库内全部权限码）
     * @param perms     显式授予的权限码（超管此处仍给全量，便于授权界面回显）
     */

    /** MDS 内置角色（operator/viewer 只列平台级静态码；业务域授权随各域 XxModule 的 roleGrants 并入）。 */
    public static List<RoleDef> roles() {
        List<String> allPerms = permissions().stream().map(PermDef::code).toList();
        // 操作员：可维护但不能删（主数据删除的影响面比新建大，默认不给）
        List<String> operator = List.of(
                PermissionCodes.DICT_LIST, PermissionCodes.DICT_SAVE);
        // 只读：各域 view
        List<String> viewer = List.of(
                PermissionCodes.DICT_LIST);
        List<RoleDef> r = new ArrayList<>();
        r.add(new RoleDef(MdsRoles.ADMIN, "MDS 管理员", true, allPerms));
        r.add(new RoleDef(MdsRoles.OPERATOR, "MDS 操作员", false, operator));
        r.add(new RoleDef(MdsRoles.VIEWER, "MDS 只读", false, viewer));
        return r;
    }

    // ================================================================ 译文

    /**
     * 译文定义（双语成对，便于人工校对时对照）。
     *
     * @param code 键（与菜单 i18n_code / 前端 {@code t(key)} 对齐）
     * @param zh   简体中文（<b>强制兜底，必填</b>）
     * @param en   英文
     */

    /** MDS 控制台文案（平台级静态部分：概览/静态分组/系统配置/外壳；域内文案随各 XxModule）。 */
    public static List<TextDef> texts() {
        List<TextDef> t = new ArrayList<>();
        // —— 菜单与分组 ——
        t.add(new TextDef("mds.nav.dashboard", "概览", "Overview"));
        t.add(new TextDef("mds.nav.group.product", "产品管理", "Products"));
        t.add(new TextDef("mds.nav.group.system", "系统配置", "System settings"));
        t.add(new TextDef("mds.nav.group.equipment", "设备管理", "Equipment"));
        t.add(new TextDef("mds.nav.menus", "菜单管理", "Menus"));
        t.add(new TextDef("mds.nav.menus.action.save", "菜单·维护", "Menu · save"));
        t.add(new TextDef("mds.nav.menus.action.delete", "菜单·删除", "Menu · delete"));
        t.add(new TextDef("mds.nav.menus.action.grant", "菜单·授权", "Menu · grant"));
        t.add(new TextDef("mds.nav.permissions", "权限管理", "Permissions"));
        t.add(new TextDef("mds.nav.permissions.action.save", "权限·维护", "Permission · save"));
        t.add(new TextDef("mds.nav.permissions.action.delete", "权限·删除", "Permission · delete"));
        t.add(new TextDef("mds.nav.rolesAdmin", "角色管理", "Roles"));
        t.add(new TextDef("mds.nav.rolesAdmin.action.save", "角色·维护", "Role · save"));
        t.add(new TextDef("mds.nav.rolesAdmin.action.delete", "角色·删除", "Role · delete"));
        t.add(new TextDef("mds.nav.rolesAdmin.action.grant", "角色·授权", "Role · grant"));
        t.add(new TextDef("mds.nav.i18n", "多语言", "Languages & i18n"));
        t.add(new TextDef("mds.nav.i18n.action.save", "多语言·维护", "i18n · save"));
        t.add(new TextDef("mds.nav.i18n.action.delete", "多语言·删除", "i18n · delete"));
        t.add(new TextDef("mds.nav.i18n.action.locale", "多语言·语言目录", "i18n · locales"));
        t.add(new TextDef("mds.nav.orgs", "组织管理", "Organization"));
        t.add(new TextDef("mds.nav.users", "人员管理", "Users"));
        // —— 数据字典 ——
        t.add(new TextDef("mds.nav.dicts", "数据字典", "Data dictionaries"));
        t.add(new TextDef("mds.nav.dicts.action.save", "数据字典·维护", "Dictionary · save"));
        t.add(new TextDef("mds.nav.dicts.action.delete", "数据字典·删除", "Dictionary · delete"));
        // —— 外壳 ——
        t.add(new TextDef("mds.shell.brandSub", "主数据服务", "Master Data Service"));
        t.add(new TextDef("mds.shell.tagline", "定义向下、实绩向上", "Definitions down, actuals up"));
        t.add(new TextDef("mds.shell.envDev", "开发环境", "Development"));
        return t;
    }

    /** 简体中文译文包（key → 中文）。 */
    public static Map<String, String> zhMap() {
        Map<String, String> m = new LinkedHashMap<>();
        for (TextDef t : texts()) {
            m.put(t.code(), t.zh());
        }
        return m;
    }

    /** 英文译文包（key → 英文）。 */
    public static Map<String, String> enMap() {
        Map<String, String> m = new LinkedHashMap<>();
        for (TextDef t : texts()) {
            m.put(t.code(), t.en());
        }
        return m;
    }
}
