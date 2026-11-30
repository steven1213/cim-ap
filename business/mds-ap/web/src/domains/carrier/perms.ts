// 载具域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 载具（V31：SEMI E87 Carrier 口径，AMHS 全链物理载体台账）
  carrier: {
    view: 'mds:carrier:view',
    create: 'mds:carrier:create',
    update: 'mds:carrier:update',
    delete: 'mds:carrier:delete',
  },
} as const;
