// 动态查询/视图引擎域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 动态查询/视图引擎（V39）
  queryDef: {
    view: 'mds:queryDef:view',
    create: 'mds:queryDef:create',
    update: 'mds:queryDef:update',
    delete: 'mds:queryDef:delete',
  },
  viewModel: {
    view: 'mds:viewModel:view',
    create: 'mds:viewModel:create',
    update: 'mds:viewModel:update',
    delete: 'mds:viewModel:delete',
  },
  dynamicView: 'mds:dynamic:view',
} as const;
