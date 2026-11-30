// 原因码域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 原因码：WIP 事件归因主数据（树即码；消费方 MES 运行域按事件引用）
  reason: {
    view: 'mds:reason:view',
    create: 'mds:reason:create',
    update: 'mds:reason:update',
    delete: 'mds:reason:delete',
  },
} as const;
