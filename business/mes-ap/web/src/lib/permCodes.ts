// MES 权限码常量（前端镜像）——与后端 MesPermissions / MesConsoleCatalog.permissions() 三处同步：
//   后端 MesPermissions → 种子入库 → 本文件（<Can perm> 引用）。
// 只用于体验（按钮显隐、路由守卫）；权威鉴权永远在后端 @PreAuthorize。
//
// ⚠️ dev 通道（cim.auth.enabled=false）无 IAM 身份：main.tsx 的权限注入对 dev 恒放行，
//    因此 <Can> 在本机起步不会把按钮全藏掉。

export const MES_PERMS = {
  projection: { view: 'mes:projection:view' },
  productOrder: {
    view: 'mes:product-order:view',
    create: 'mes:product-order:create',
    update: 'mes:product-order:update',
    confirm: 'mes:product-order:confirm',
    cancel: 'mes:product-order:cancel',
  },
  workOrder: {
    view: 'mes:work-order:view',
    create: 'mes:work-order:create',
    release: 'mes:work-order:release',
    complete: 'mes:work-order:complete',
    cancel: 'mes:work-order:cancel',
  },
  lot: {
    view: 'mes:lot:view',
    create: 'mes:lot:create',
    release: 'mes:lot:release',
    cancel: 'mes:lot:cancel',
  },
  npwLot: {
    view: 'mes:npw-lot:view',
    create: 'mes:npw-lot:create',
    release: 'mes:npw-lot:release',
    cancel: 'mes:npw-lot:cancel',
  },
  orderInbox: {
    view: 'mes:order-inbox:view',
    resolve: 'mes:order-inbox:resolve',
  },
  carrier: {
    view: 'mes:carrier:view',
    manage: 'mes:carrier:manage',
  },
  carrierSpec: {
    view: 'mes:carrier-spec:view',
  },
  execution: {
    view: 'mes:execution:view',
    operate: 'mes:execution:operate',
    release: 'mes:execution:release',
  },
  erpMapping: { manage: 'mes:erp-mapping:manage' },
  // 平台管理组（端点在本 ap 暴露的 cim-system 控制器上，码源平台 sys:*）
  dict: {
    view: 'sys:dict:list',
    save: 'sys:dict:save',
    delete: 'sys:dict:remove',
  },
  menu: {
    view: 'sys:menu:list',
    save: 'sys:menu:save',
    delete: 'sys:menu:remove',
  },
  role: {
    view: 'sys:role:list',
    save: 'sys:role:save',
    delete: 'sys:role:remove',
    grant: 'sys:role:grant',
  },
  permission: {
    view: 'sys:permission:list',
    save: 'sys:permission:save',
    delete: 'sys:permission:remove',
  },
  i18n: {
    view: 'sys:i18n:list',
    save: 'sys:i18n:save',
    delete: 'sys:i18n:remove',
    locale: 'sys:i18n:locale',
  },
  org: { view: 'mes:org:view' },
  user: { view: 'mes:user:view' },
} as const;
