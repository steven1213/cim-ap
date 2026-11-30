package com.cim.mds.server.meta;

/**
 * MDS 控制台内置角色码——各域模块声明授权时引用（避免域包反向依赖 console 装配层）。
 */
public final class MdsRoles {

    /** 超级管理员（全量授权，无需逐码声明）。 */
    public static final String ADMIN = "MDS_ADMIN";
    /** 操作员：可维护不能删（主数据删除影响面大，默认不授）。 */
    public static final String OPERATOR = "MDS_OPERATOR";
    /** 只读。 */
    public static final String VIEWER = "MDS_VIEWER";

    private MdsRoles() {
    }
}
