// 检验标准域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 检验标准（V33：AQL/检验项模板）
  inspection: {
    view: 'mds:inspection:view',
    create: 'mds:inspection:create',
    update: 'mds:inspection:update',
    delete: 'mds:inspection:delete',
  },
} as const;
