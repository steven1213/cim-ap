// 光罩域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 光罩（V32：光刻关键耗材级主数据，工序/流程步骤按 code 引用）
  reticle: {
    view: 'mds:reticle:view',
    create: 'mds:reticle:create',
    update: 'mds:reticle:update',
    delete: 'mds:reticle:delete',
  },
} as const;
