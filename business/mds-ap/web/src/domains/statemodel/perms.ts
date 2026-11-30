// 状态模型域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 状态模型：模型/状态集/转换矩阵均页面维护（SEMI E30 状态机口径）
  stateModel: {
    view: 'mds:stateModel:view',
    create: 'mds:stateModel:create',
    update: 'mds:stateModel:update',
    delete: 'mds:stateModel:delete',
  },
} as const;
