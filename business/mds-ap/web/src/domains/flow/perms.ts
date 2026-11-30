// 制造流程域权限码（R4 域自注册；由 lib/permCodes.ts 类型化装配进 MDS_PERMS）。
export const perms = {
  // 制造流程：Route 口径（XML 画布为源 + 拖拽编辑 + 图校验发布）
  flow: {
    view: 'mds:flow:view',
    create: 'mds:flow:create',
    update: 'mds:flow:update',
    delete: 'mds:flow:delete',
    validate: 'mds:flow:validate',
  },
  // ICM 统一指派（V22：ContextChain 三 scope 一张表，三层分开授权）
  opAssign: {
    view: 'mds:opAssign:view',
    create: 'mds:opAssign:create',
    update: 'mds:opAssign:update',
    delete: 'mds:opAssign:delete',
  },
  flowAssign: {
    view: 'mds:flowAssign:view',
    create: 'mds:flowAssign:create',
    update: 'mds:flowAssign:update',
    delete: 'mds:flowAssign:delete',
  },
  stepAssign: {
    view: 'mds:stepAssign:view',
    create: 'mds:stepAssign:create',
    update: 'mds:stepAssign:update',
    delete: 'mds:stepAssign:delete',
  },
  // KV 约束参数（context 三层）
  opAttr: { view: 'mds:opAttr:view', update: 'mds:opAttr:update' },
  flowAttr: { view: 'mds:flowAttr:view', update: 'mds:flowAttr:update' },
  stepAttr: { view: 'mds:stepAttr:view', update: 'mds:stepAttr:update' },
  // 参数定义字典 / 产品绑定
  paramDef: {
    view: 'mds:paramDef:view',
    create: 'mds:paramDef:create',
    update: 'mds:paramDef:update',
    delete: 'mds:paramDef:delete',
  },
  productFlow: {
    view: 'mds:productFlow:view',
    create: 'mds:productFlow:create',
    update: 'mds:productFlow:update',
    delete: 'mds:productFlow:delete',
  },
  // 工序库：P-T-R-O 四层建模 O 层（Operation 独立主数据，跨路线复用；V20）
  operation: {
    view: 'mds:operation:view',
    create: 'mds:operation:create',
    update: 'mds:operation:update',
    delete: 'mds:operation:delete',
  },
  // 配方解算契约（V29）：POST /recipe/resolve 执行权（工序可变参数维护复用 operation.update）
  recipeResolve: {
    resolve: 'mds:recipe:resolve',
  },
} as const;
