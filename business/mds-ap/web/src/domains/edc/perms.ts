// EDC 数采域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // EDC 工程数采（V28：参数集 / 设备接口映射 / 方案）
  edcSet: {
    view: 'mds:edcSet:view',
    create: 'mds:edcSet:create',
    update: 'mds:edcSet:update',
    delete: 'mds:edcSet:delete',
  },
  edcTpl: {
    view: 'mds:edcTpl:view',
    create: 'mds:edcTpl:create',
    update: 'mds:edcTpl:update',
    delete: 'mds:edcTpl:delete',
  },
  edcMap: {
    view: 'mds:edcMap:view',
    create: 'mds:edcMap:create',
    update: 'mds:edcMap:update',
    delete: 'mds:edcMap:delete',
  },
  edcPlan: {
    view: 'mds:edcPlan:view',
    create: 'mds:edcPlan:create',
    update: 'mds:edcPlan:update',
    delete: 'mds:edcPlan:delete',
  },
} as const;
