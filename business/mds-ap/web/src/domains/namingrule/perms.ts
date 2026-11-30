// 编码规则域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 编码规则：配置化 Key Generation（模板段 + 分桶计数器），各域 create 同事务守门
  namingRule: {
    view: 'mds:namingRule:view',
    create: 'mds:namingRule:create',
    update: 'mds:namingRule:update',
    delete: 'mds:namingRule:delete',
  },
} as const;
