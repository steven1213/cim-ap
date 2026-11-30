package com.cim.mds.server.meta;

import java.util.List;

/**
 * 角色定义（契约类型）。
 *
 * @param code      角色码
 * @param name      显示名
 * @param superRole 超管标记（true = 全量授权 + 菜单含按钮节点）
 * @param perms     授权权限码列表
 */
public record RoleDef(String code, String name, boolean superRole, List<String> perms) {
}
