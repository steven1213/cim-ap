package com.cim.mds.server.meta;

/**
 * 权限码定义（契约类型）：code 须与 {@code MdsPermissions} 常量一致。
 *
 * @param code 权限码（三段式 {@code mds:res:action}）
 * @param name 中文名（种子写 {@code sys_permission.name}）
 */
public record PermDef(String code, String name) {
}
