// 班组排班域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 班组排班（V17）：班次/班制/排班三块共用一组码（维护人是同一批管理员）
  shift: {
    view: 'mds:shift:view',
    create: 'mds:shift:create',
    update: 'mds:shift:update',
    delete: 'mds:shift:delete',
  },
  // 交接班记录：值班人员全员可写，与排班管理员分开
  shiftlog: {
    view: 'mds:shiftlog:view',
    save: 'mds:shiftlog:save',
  },
  // 换班申请（V19）：员工自助发起，全员可写，与排班管理员分开
  shiftswap: {
    view: 'mds:shiftswap:view',
    save: 'mds:shiftswap:save',
  },
} as const;
