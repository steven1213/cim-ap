package com.cim.mes.server.console;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.cim.system.menu.MenuType;

/**
 * MES 控制台目录（菜单树 / 权限码 / 角色 / 译文）——种子的<b>单一事实源</b>。
 *
 * <p>与 MDS / RMS / approval 同构：菜单节点只存 {@code i18n_code} 不存中文，
 * 文案在 {@code sys_i18n} 里按语言给（键与前端内置包 {@code lib/i18n/messages.ts}
 * 对齐）。新增页面 = 前端建一个 tsx + 本目录加一行菜单 + 译文，App.tsx 零改动。</p>
 *
 * <p>MES 起步只有执行态投影查询一页（P1 边界）；后续 WIP 域按同样方式在此登记。</p>
 */
public final class MesConsoleCatalog {

    private MesConsoleCatalog() {}

    // ================================================================ 菜单树

    /** 菜单定义（与 MDS/RMS 同构，见彼处 javadoc）。 */
    public record MenuDef(String key, String parentKey, MenuType type, String path, String component,
                          String i18nCode, String icon, String permCode, int sortNo) {
    }

    /** MES 控制台菜单树（父先于子）。 */
    public static List<MenuDef> menus() {
        List<MenuDef> m = new ArrayList<>();
        // —— 工作台（不绑权限：登录后的落脚页）——
        m.add(dir("grp.portal", "nav.group.portal", 10));
        m.add(menu("dashboard", "grp.portal", "/", "DashboardPage", "nav.dashboard", "gauge", null, 10));

        // —— 订单执行（生产订单 / 工单 / ERP 集成待办）——
        m.add(dir("grp.orders", "nav.group.orders", 15));
        m.add(menu("productOrders", "grp.orders", "/product-orders", "ProductOrderPage",
                "nav.productOrders", "clipboard", MesPermissions.PRODUCT_ORDER_VIEW, 10));
        m.add(menu("workOrders", "grp.orders", "/work-orders", "WorkOrderPage",
                "nav.workOrders", "list", MesPermissions.WORK_ORDER_VIEW, 20));
        m.add(menu("lots", "grp.orders", "/lots", "LotPage",
                "nav.lots", "layers", MesPermissions.LOT_VIEW, 25));
        m.add(menu("npwLots", "grp.orders", "/npw-lots", "NpwLotPage",
                "nav.npwLots", "layers", MesPermissions.NPW_LOT_VIEW, 27));
        m.add(menu("orderInbox", "grp.orders", "/order-inbox", "OrderInboxPage",
                "nav.orderInbox", "warning", MesPermissions.ORDER_INBOX_VIEW, 30));

        // —— 载具管理（实例层唯一权威；规格投影自 MDS 单向下发，只读视图）——
        m.add(dir("grp.carrier", "nav.group.carrier", 22));
        m.add(menu("carriers", "grp.carrier", "/carriers", "CarrierPage",
                "nav.carriers", "box", MesPermissions.CARRIER_VIEW, 10));
        m.add(button("btn.carrier.create", "carriers", "nav.carriers.action.create",
                MesPermissions.CARRIER_MANAGE, 10));
        m.add(button("btn.carrier.manage", "carriers", "nav.carriers.action.manage",
                MesPermissions.CARRIER_MANAGE, 20));
        m.add(menu("carrierSpecs", "grp.carrier", "/carrier-specs", "CarrierSpecProjectionPage",
                "nav.carrierSpecs", "database", MesPermissions.CARRIER_SPEC_VIEW, 20));

        // —— 执行态（MDS 发布投影的只读视图）——
        m.add(dir("grp.execution", "nav.group.execution", 20));
        m.add(menu("projections", "grp.execution", "/projections", "ProjectionPage",
                "nav.projections", "database", MesPermissions.PROJECTION_VIEW, 10));
        // —— 路线执行工作台（V8，路线执行设计 §7）——
        m.add(menu("execution", "grp.execution", "/execution", "ExecutionPage",
                "nav.execution", "play-circle", MesPermissions.EXECUTION_VIEW, 20));
        // —— 设备执行页（V9，设备执行域设计 §4.1）——
        m.add(menu("equipExec", "grp.execution", "/equipment-execution", "EquipmentExecutionPage",
                "nav.equipExec", "tool", MesPermissions.EXECUTION_VIEW, 15));
        m.add(button("btn.execution.operate", "execution", "nav.execution.action.operate",
                MesPermissions.EXECUTION_OPERATE, 10));
        m.add(button("btn.execution.release", "execution", "nav.execution.action.release",
                MesPermissions.EXECUTION_RELEASE, 20));

        // —— 系统配置（对齐 MDS：字典/菜单/权限/角色/多语言走本 ap 暴露的平台端点；
        //    组织/人员只读——主数据在 IAM，经目录代理取数）——
        m.add(dir("grp.system", "nav.group.system", 25));
        m.add(menu("dicts", "grp.system", "/dicts", "DictPage",
                "nav.dicts", "list", MesPermissions.SYS_DICT_LIST, 10));
        m.add(button("btn.dict.save", "dicts", "nav.dicts.action.save",
                MesPermissions.SYS_DICT_SAVE, 10));
        m.add(button("btn.dict.delete", "dicts", "nav.dicts.action.delete",
                MesPermissions.SYS_DICT_REMOVE, 20));

        m.add(menu("menuAdmin", "grp.system", "/menus", "MenusAdminPage",
                "nav.menus", "layers", MesPermissions.SYS_MENU_LIST, 60));
        m.add(button("btn.menu.save", "menuAdmin", "nav.menus.action.save",
                MesPermissions.SYS_MENU_SAVE, 10));
        m.add(button("btn.menu.delete", "menuAdmin", "nav.menus.action.delete",
                MesPermissions.SYS_MENU_REMOVE, 20));
        m.add(button("btn.menu.grant", "menuAdmin", "nav.menus.action.grant",
                MesPermissions.SYS_ROLE_GRANT, 30));

        m.add(menu("permissionsAdmin", "grp.system", "/permissions", "PermissionsAdminPage",
                "nav.permissions", "shield", MesPermissions.SYS_PERM_LIST, 61));
        m.add(button("btn.permission.save", "permissionsAdmin", "nav.permissions.action.save",
                MesPermissions.SYS_PERM_SAVE, 10));
        m.add(button("btn.permission.delete", "permissionsAdmin", "nav.permissions.action.delete",
                MesPermissions.SYS_PERM_REMOVE, 20));

        m.add(menu("rolesAdmin", "grp.system", "/roles-admin", "RolesAdminPage",
                "nav.rolesAdmin", "users", MesPermissions.SYS_ROLE_LIST, 62));
        m.add(button("btn.role.save", "rolesAdmin", "nav.rolesAdmin.action.save",
                MesPermissions.SYS_ROLE_SAVE, 10));
        m.add(button("btn.role.delete", "rolesAdmin", "nav.rolesAdmin.action.delete",
                MesPermissions.SYS_ROLE_REMOVE, 20));
        m.add(button("btn.role.grant", "rolesAdmin", "nav.rolesAdmin.action.grant",
                MesPermissions.SYS_ROLE_GRANT, 30));

        m.add(menu("i18nAdmin", "grp.system", "/i18n", "I18nAdminPage",
                "nav.i18n", "check", MesPermissions.SYS_I18N_LIST, 63));
        m.add(button("btn.i18n.save", "i18nAdmin", "nav.i18n.action.save",
                MesPermissions.SYS_I18N_SAVE, 10));
        m.add(button("btn.i18n.delete", "i18nAdmin", "nav.i18n.action.delete",
                MesPermissions.SYS_I18N_REMOVE, 20));
        m.add(button("btn.i18n.locale", "i18nAdmin", "nav.i18n.action.locale",
                MesPermissions.SYS_I18N_LOCALE, 30));

        // 组织/人员：只读（无 BUTTON 节点），入口码 mes:org:view / mes:user:view
        m.add(menu("orgs", "grp.system", "/orgs", "OrgPage",
                "nav.orgs", "tree", MesPermissions.ORG_VIEW, 64));
        m.add(menu("users", "grp.system", "/users", "UsersPage",
                "nav.users", "user", MesPermissions.USER_VIEW, 65));
        return m;
    }

    private static MenuDef menu(String key, String parentKey, String path, String component,
                                String i18nCode, String icon, String permCode, int sortNo) {
        return new MenuDef(key, parentKey, MenuType.MENU, path, component, i18nCode, icon, permCode, sortNo);
    }

    private static MenuDef dir(String key, String i18nCode, int sortNo) {
        return new MenuDef(key, null, MenuType.DIR, null, null, i18nCode, null, null, sortNo);
    }

    /** 按钮节点：i18n 码显式传入（sys_menu.i18n_code 全库唯一）。 */
    private static MenuDef button(String key, String parentKey, String i18nCode, String permCode, int sortNo) {
        return new MenuDef(key, parentKey, MenuType.BUTTON, null, null, i18nCode, null, permCode, sortNo);
    }

    // ================================================================ 权限

    /** 权限码目录（code 与 {@link MesPermissions} 对齐）。 */
    public record PermDef(String code, String name) {
    }

    /** MES 权限码目录。 */
    public static List<PermDef> permissions() {
        return List.of(
                // —— 平台管理组（码源 cim-system，端点在本 ap 暴露）——
                new PermDef(MesPermissions.SYS_DICT_LIST, "数据字典查看"),
                new PermDef(MesPermissions.SYS_DICT_SAVE, "数据字典维护"),
                new PermDef(MesPermissions.SYS_DICT_REMOVE, "数据字典删除"),
                new PermDef(MesPermissions.SYS_MENU_LIST, "菜单查看"),
                new PermDef(MesPermissions.SYS_MENU_SAVE, "菜单维护"),
                new PermDef(MesPermissions.SYS_MENU_REMOVE, "菜单删除"),
                new PermDef(MesPermissions.SYS_ROLE_LIST, "角色查看"),
                new PermDef(MesPermissions.SYS_ROLE_SAVE, "角色维护"),
                new PermDef(MesPermissions.SYS_ROLE_REMOVE, "角色删除"),
                new PermDef(MesPermissions.SYS_ROLE_GRANT, "角色授权"),
                new PermDef(MesPermissions.SYS_PERM_LIST, "权限查看"),
                new PermDef(MesPermissions.SYS_PERM_SAVE, "权限维护"),
                new PermDef(MesPermissions.SYS_PERM_REMOVE, "权限删除"),
                new PermDef(MesPermissions.SYS_I18N_LIST, "译文查看"),
                new PermDef(MesPermissions.SYS_I18N_SAVE, "译文维护"),
                new PermDef(MesPermissions.SYS_I18N_REMOVE, "译文删除"),
                new PermDef(MesPermissions.SYS_I18N_LOCALE, "语言目录维护"),
                new PermDef(MesPermissions.ORG_VIEW, "组织目录查看（只读，主数据在 IAM）"),
                new PermDef(MesPermissions.USER_VIEW, "人员目录查看（只读，主数据在 IAM）"),
                // —— MES 业务域 ——
                new PermDef(MesPermissions.PROJECTION_VIEW, "执行态投影查看"),
                new PermDef(MesPermissions.EXECUTION_VIEW, "路线执行查看"),
                new PermDef(MesPermissions.EXECUTION_OPERATE, "路线执行操作（过站/报工/暂停）"),
                new PermDef(MesPermissions.EXECUTION_RELEASE, "路线执行放行（暂停批次恢复）"),
                new PermDef(MesPermissions.PRODUCT_ORDER_VIEW, "生产订单查看"),
                new PermDef(MesPermissions.PRODUCT_ORDER_CREATE, "生产订单创建"),
                new PermDef(MesPermissions.PRODUCT_ORDER_UPDATE, "生产订单草稿编辑"),
                new PermDef(MesPermissions.PRODUCT_ORDER_CONFIRM, "生产订单确认"),
                new PermDef(MesPermissions.PRODUCT_ORDER_CANCEL, "生产订单取消"),
                new PermDef(MesPermissions.WORK_ORDER_VIEW, "工单查看"),
                new PermDef(MesPermissions.WORK_ORDER_CREATE, "工单创建"),
                new PermDef(MesPermissions.WORK_ORDER_RELEASE, "工单发工"),
                new PermDef(MesPermissions.WORK_ORDER_COMPLETE, "工单完工"),
                new PermDef(MesPermissions.WORK_ORDER_CANCEL, "工单撤销"),
                new PermDef(MesPermissions.LOT_VIEW, "批次查看"),
                new PermDef(MesPermissions.LOT_CREATE, "批次创建"),
                new PermDef(MesPermissions.LOT_RELEASE, "批次发放"),
                new PermDef(MesPermissions.LOT_CANCEL, "批次作废"),
                new PermDef(MesPermissions.NPW_LOT_VIEW, "NPW 批次查看"),
                new PermDef(MesPermissions.NPW_LOT_CREATE, "NPW 批次创建"),
                new PermDef(MesPermissions.NPW_LOT_RELEASE, "NPW 批次发放"),
                new PermDef(MesPermissions.NPW_LOT_CANCEL, "NPW 批次作废"),
                new PermDef(MesPermissions.CARRIER_VIEW, "载具查看"),
                new PermDef(MesPermissions.CARRIER_MANAGE, "载具操作（创建/绑定/清洗/停用/报废）"),
                new PermDef(MesPermissions.CARRIER_SPEC_VIEW, "载具规格投影查看（MDS 下发，只读）"),
                new PermDef(MesPermissions.ORDER_INBOX_VIEW, "集成待办查看"),
                new PermDef(MesPermissions.ORDER_INBOX_RESOLVE, "集成待办处理"),
                new PermDef(MesPermissions.ERP_MAPPING_MANAGE, "ERP 编码映射维护"));
    }

    // ================================================================ 角色

    /** MES 管理员角色码（超管：短路展开为库内全部启用权限码）。 */
    public static final String ROLE_ADMIN = "MES_ADMIN";

    /** 角色定义。 */
    public record RoleDef(String code, String name, boolean superRole, List<String> perms) {
    }

    /** MES 内置角色。 */
    public static List<RoleDef> roles() {
        return List.of(new RoleDef(ROLE_ADMIN, "MES 管理员", true,
                permissions().stream().map(PermDef::code).toList()));
    }

    // ================================================================ 译文

    /** 译文定义（双语成对，便于人工校对时对照）。 */
    public record TextDef(String code, String zh, String en) {
    }

    /** MES 控制台文案（菜单名 / 分组名），与前端内置包 nav.* 对齐。 */
    public static List<TextDef> texts() {
        return List.of(
                new TextDef("nav.group.portal", "工作台", "Workbench"),
                new TextDef("nav.dashboard", "工作台", "Dashboard"),
                new TextDef("nav.group.execution", "执行态", "Execution"),
                new TextDef("nav.projections", "主数据投影", "Master Data Projections"),
                new TextDef("nav.execution", "批次执行", "Lot Execution"),
                new TextDef("nav.equipExec", "设备执行", "Equipment Execution"),
                new TextDef("nav.execution.action.operate", "执行·过站报工", "Execution · track & move"),
                new TextDef("nav.execution.action.release", "执行·放行", "Execution · release hold"),
                new TextDef("nav.group.orders", "订单执行", "Order execution"),
                new TextDef("nav.productOrders", "生产订单", "Product orders"),
                new TextDef("nav.workOrders", "工单", "Work orders"),
                new TextDef("nav.lots", "批次", "Lots"),
                new TextDef("nav.npwLots", "NPW 批次", "NPW lots"),
                new TextDef("nav.orderInbox", "集成待办", "Integration inbox"),
                // —— 载具管理组（V7：实例层唯一权威 + 规格投影只读）——
                new TextDef("nav.group.carrier", "载具管理", "Carriers"),
                new TextDef("nav.carriers", "载具台账", "Carriers"),
                new TextDef("nav.carriers.action.create", "载具·批量创建", "Carrier · batch create"),
                new TextDef("nav.carriers.action.manage", "载具·生命周期操作", "Carrier · lifecycle actions"),
                new TextDef("nav.carrierSpecs", "载具规格", "Carrier specs"),
                // —— 系统配置组（对齐 MDS 七页）——
                new TextDef("nav.group.system", "系统配置", "System settings"),
                new TextDef("nav.dicts", "数据字典", "Data dictionaries"),
                new TextDef("nav.dicts.action.save", "数据字典·维护", "Dictionary · save"),
                new TextDef("nav.dicts.action.delete", "数据字典·删除", "Dictionary · delete"),
                new TextDef("nav.menus", "菜单管理", "Menus"),
                new TextDef("nav.menus.action.save", "菜单·维护", "Menu · save"),
                new TextDef("nav.menus.action.delete", "菜单·删除", "Menu · delete"),
                new TextDef("nav.menus.action.grant", "菜单·授权", "Menu · grant"),
                new TextDef("nav.permissions", "权限管理", "Permissions"),
                new TextDef("nav.permissions.action.save", "权限·维护", "Permission · save"),
                new TextDef("nav.permissions.action.delete", "权限·删除", "Permission · delete"),
                new TextDef("nav.rolesAdmin", "角色管理", "Roles"),
                new TextDef("nav.rolesAdmin.action.save", "角色·维护", "Role · save"),
                new TextDef("nav.rolesAdmin.action.delete", "角色·删除", "Role · delete"),
                new TextDef("nav.rolesAdmin.action.grant", "角色·授权", "Role · grant"),
                new TextDef("nav.i18n", "多语言", "Languages & i18n"),
                new TextDef("nav.i18n.action.save", "多语言·维护", "i18n · save"),
                new TextDef("nav.i18n.action.delete", "多语言·删除", "i18n · delete"),
                new TextDef("nav.i18n.action.locale", "多语言·语言目录", "i18n · locales"),
                new TextDef("nav.orgs", "组织管理", "Organization"),
                new TextDef("nav.users", "人员管理", "Users"));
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
