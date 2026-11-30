// WIP 规则域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // WIP 规则域（V40：优先级等级 / Hold 类型 / 合批对齐规则）
  lotPriority: {
    view: 'mds:lotPriority:view',
    create: 'mds:lotPriority:create',
    update: 'mds:lotPriority:update',
    delete: 'mds:lotPriority:delete',
  },
  holdType: {
    view: 'mds:holdType:view',
    create: 'mds:holdType:create',
    update: 'mds:holdType:update',
    delete: 'mds:holdType:delete',
  },
  batchRule: {
    view: 'mds:batchRule:view',
    create: 'mds:batchRule:create',
    update: 'mds:batchRule:update',
    delete: 'mds:batchRule:delete',
  },
  equipQual: {
    view: 'mds:equipQual:view',
    create: 'mds:equipQual:create',
    update: 'mds:equipQual:update',
    delete: 'mds:equipQual:delete',
  },
  samplingPlan: {
    view: 'mds:samplingPlan:view',
    create: 'mds:samplingPlan:create',
    update: 'mds:samplingPlan:update',
    delete: 'mds:samplingPlan:delete',
  },
  materialAlias: {
    view: 'mds:materialAlias:view',
    create: 'mds:materialAlias:create',
    update: 'mds:materialAlias:update',
    delete: 'mds:materialAlias:delete',
  },
  waferMap: {
    view: 'mds:waferMap:view',
    create: 'mds:waferMap:create',
    update: 'mds:waferMap:update',
    delete: 'mds:waferMap:delete',
  },
} as const;
