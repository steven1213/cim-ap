// 场地主数据域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  site: {
    view: 'mds:site:view',
    create: 'mds:site:create',
    update: 'mds:site:update',
    delete: 'mds:site:delete',
  },
  fab: {
    view: 'mds:fab:view',
    create: 'mds:fab:create',
    update: 'mds:fab:update',
    delete: 'mds:fab:delete',
  },
  area: {
    view: 'mds:area:view',
    create: 'mds:area:create',
    update: 'mds:area:update',
    delete: 'mds:area:delete',
  },
  bay: {
    view: 'mds:bay:view',
    create: 'mds:bay:create',
    update: 'mds:bay:update',
    delete: 'mds:bay:delete',
  },
  stage: {
    view: 'mds:stage:view',
    create: 'mds:stage:create',
    update: 'mds:stage:update',
    delete: 'mds:stage:delete',
  },
} as const;
