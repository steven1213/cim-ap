// 产品管理域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  tech: {
    view: 'mds:tech:view',
    create: 'mds:tech:create',
    update: 'mds:tech:update',
    delete: 'mds:tech:delete',
  },
  product: {
    view: 'mds:product:view',
    create: 'mds:product:create',
    update: 'mds:product:update',
    delete: 'mds:product:delete',
  },
} as const;
