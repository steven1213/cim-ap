// 设备域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 机型模板（v2 取代 equipmentType；ISA-95 EquipmentClass 口径，带默认约束）
  equipmentClass: {
    view: 'mds:equipmentClass:view',
    create: 'mds:equipmentClass:create',
    update: 'mds:equipmentClass:update',
    delete: 'mds:equipmentClass:delete',
  },
  // 机台组（v2 新增；ISA-95 Work Center 派工候选池，成员守门同机型）
  toolGroup: {
    view: 'mds:toolGroup:view',
    create: 'mds:toolGroup:create',
    update: 'mds:toolGroup:update',
    delete: 'mds:toolGroup:delete',
  },
  equipment: {
    view: 'mds:equipment:view',
    create: 'mds:equipment:create',
    update: 'mds:equipment:update',
    delete: 'mds:equipment:delete',
    // 专用改状态（设备执行域设计 §3.4）：车间高频操作，独立于全量编辑
    state: 'mds:equipment:state',
  },
  capability: {
    view: 'mds:capability:view',
    create: 'mds:capability:create',
    update: 'mds:capability:update',
    delete: 'mds:capability:delete',
  },
  bank: {
    view: 'mds:bank:view',
    create: 'mds:bank:create',
    update: 'mds:bank:update',
    delete: 'mds:bank:delete',
  },
} as const;
