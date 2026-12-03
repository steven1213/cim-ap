package com.cim.mes.server.console;

import com.cim.system.support.PermissionCodes;

/**
 * MES 权限码常量——与 {@link MesConsoleCatalog#permissions()} 成对维护。
 *
 * <p>命名口径 {@code mes:<域>:<动作>}，与其他 ap 的 {@code xxx:*:*} 同构。
 * 平台管理组（菜单/角色/权限/多语言/字典）直接沿用 cim-system 的 {@code sys:*}
 * 平台码——那些端点就在本 ap 暴露的 cim-system 控制器上，另立编码只会 403。</p>
 */
public final class MesPermissions {

    // ---------------- 平台管理组（码源 cim-system PermissionCodes，端点在本 ap 暴露） ----------------

    /** 数据字典（sys_dict 在线维护）。 */
    public static final String SYS_DICT_LIST = PermissionCodes.DICT_LIST;
    public static final String SYS_DICT_SAVE = PermissionCodes.DICT_SAVE;
    public static final String SYS_DICT_REMOVE = PermissionCodes.DICT_REMOVE;

    /** 菜单管理（sys_menu 在线维护 + 角色授权联动）。 */
    public static final String SYS_MENU_LIST = PermissionCodes.MENU_LIST;
    public static final String SYS_MENU_SAVE = PermissionCodes.MENU_SAVE;
    public static final String SYS_MENU_REMOVE = PermissionCodes.MENU_REMOVE;

    /** 角色管理。 */
    public static final String SYS_ROLE_LIST = PermissionCodes.ROLE_LIST;
    public static final String SYS_ROLE_SAVE = PermissionCodes.ROLE_SAVE;
    public static final String SYS_ROLE_REMOVE = PermissionCodes.ROLE_REMOVE;
    public static final String SYS_ROLE_GRANT = PermissionCodes.ROLE_GRANT;

    /** 权限管理。 */
    public static final String SYS_PERM_LIST = PermissionCodes.PERMISSION_LIST;
    public static final String SYS_PERM_SAVE = PermissionCodes.PERMISSION_SAVE;
    public static final String SYS_PERM_REMOVE = PermissionCodes.PERMISSION_REMOVE;

    /** 多语言（语言目录 + 译文）。 */
    public static final String SYS_I18N_LIST = PermissionCodes.I18N_LIST;
    public static final String SYS_I18N_SAVE = PermissionCodes.I18N_SAVE;
    public static final String SYS_I18N_REMOVE = PermissionCodes.I18N_REMOVE;
    public static final String SYS_I18N_LOCALE = PermissionCodes.I18N_LOCALE;

    // ---------------- 组织/人员目录（只读代理，主数据在 IAM） ----------------

    /** 组织目录查看（只读，无 BUTTON）。 */
    public static final String ORG_VIEW = "mes:org:view";

    /** 人员目录查看（只读，无 BUTTON）。 */
    public static final String USER_VIEW = "mes:user:view";

    /** 执行态投影查看。 */
    public static final String PROJECTION_VIEW = "mes:projection:view";

    /** 生产订单（来源无关：本地创建与 ERP 下发共用同一权限口径）。 */
    public static final String PRODUCT_ORDER_VIEW = "mes:product-order:view";
    public static final String PRODUCT_ORDER_CREATE = "mes:product-order:create";
    public static final String PRODUCT_ORDER_UPDATE = "mes:product-order:update";
    public static final String PRODUCT_ORDER_CONFIRM = "mes:product-order:confirm";
    public static final String PRODUCT_ORDER_CANCEL = "mes:product-order:cancel";

    /** 工单。 */
    public static final String WORK_ORDER_VIEW = "mes:work-order:view";
    public static final String WORK_ORDER_CREATE = "mes:work-order:create";
    public static final String WORK_ORDER_RELEASE = "mes:work-order:release";
    public static final String WORK_ORDER_COMPLETE = "mes:work-order:complete";
    public static final String WORK_ORDER_CANCEL = "mes:work-order:cancel";

    /** 批次（Lot，WIP 最小追溯单元）。 */
    public static final String LOT_VIEW = "mes:lot:view";
    public static final String LOT_CREATE = "mes:lot:create";
    public static final String LOT_RELEASE = "mes:lot:release";
    public static final String LOT_CANCEL = "mes:lot:cancel";

    /** NPW 批次（非产品片：独立数量账与生命周期，不挂工单）。 */
    public static final String NPW_LOT_VIEW = "mes:npw-lot:view";
    public static final String NPW_LOT_CREATE = "mes:npw-lot:create";
    public static final String NPW_LOT_RELEASE = "mes:npw-lot:release";
    public static final String NPW_LOT_CANCEL = "mes:npw-lot:cancel";

    /** 载具（实例层唯一权威：批量创建/绑定/清洗/停用/报废；V7）。 */
    public static final String CARRIER_VIEW = "mes:carrier:view";
    public static final String CARRIER_MANAGE = "mes:carrier:manage";

    /** 载具规格投影（MDS 下发的只读视图；V7）。 */
    public static final String CARRIER_SPEC_VIEW = "mes:carrier-spec:view";

    /** 路线执行（V8）：上下文/图/履历只读。 */
    public static final String EXECUTION_VIEW = "mes:execution:view";
    /** 路线执行：四段事务 + HOLD（任意执行权限者）。 */
    public static final String EXECUTION_OPERATE = "mes:execution:operate";
    /** 路线执行：放行（独立权限——谁都能 Hold、指定职能 Release，Lot-Step 分权）。 */
    public static final String EXECUTION_RELEASE = "mes:execution:release";

    /** ERP 集成待办箱。 */
    public static final String ORDER_INBOX_VIEW = "mes:order-inbox:view";
    public static final String ORDER_INBOX_RESOLVE = "mes:order-inbox:resolve";

    /** ERP 编码映射维护（翻译器的字典，新增 ERP 只加数据不改代码）。 */
    public static final String ERP_MAPPING_MANAGE = "mes:erp-mapping:manage";

    private MesPermissions() {}
}
