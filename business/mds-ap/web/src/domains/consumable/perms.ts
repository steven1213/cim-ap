// 耗材域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 耗材台账（V34）
  consumable: {
    view: 'mds:consumable:view',
    create: 'mds:consumable:create',
    update: 'mds:consumable:update',
    delete: 'mds:consumable:delete',
  },
  // 消耗品 BOM（V38：工序×规格消耗契约）
  consBom: {
    view: 'mds:consBom:view',
    create: 'mds:consBom:create',
    update: 'mds:consBom:update',
    delete: 'mds:consBom:delete',
  },
} as const;
