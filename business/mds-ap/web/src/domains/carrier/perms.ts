// 载具规格域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 载具规格（V45 域重写：规格层主数据归 MDS；阈值随 mds.carrier.spec.changed 下发 MES）
  carrierSpec: {
    view: 'mds:carrier-spec:view',
    create: 'mds:carrier-spec:create',
    update: 'mds:carrier-spec:update',
    delete: 'mds:carrier-spec:delete',
  },
} as const;
