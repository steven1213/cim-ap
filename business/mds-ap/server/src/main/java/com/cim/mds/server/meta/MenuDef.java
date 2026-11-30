package com.cim.mds.server.meta;

import com.cim.system.menu.MenuType;

/**
 * 菜单定义（契约类型——console 装配层与各域模块共用）。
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
public record MenuDef(String key, String parentKey, MenuType type, String path, String component,
                      String i18nCode, String icon, String permCode, int sortNo) {
}
