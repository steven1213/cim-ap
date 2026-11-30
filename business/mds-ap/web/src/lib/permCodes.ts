// MDS 权限码常量（前端镜像）——R4 起本文件只做**类型化装配**：各域权限码在
// `src/domains/<域>/perms.ts` 自声明（与后端 MdsDomainModule SPI 同哲学），此处
// 按域显式装配为 `MDS_PERMS` 字面量（spread 保留字面量类型，页面 `MDS_PERMS.x.y`
// 的自动补全与拼写检查不回退）。加域 = 建域 perms 文件 + 本文件 2 行。
//
// ⚠️ 三处必须同步：后端 `XxModule.perms()`（R1 SPI）→ `MdsConsoleSeedService` 入库
//    → 本文件（前端 `<Can perm>` 引用）。只改一处会得到「按钮在但 403」或「权限在但按钮不显示」。
//
// 只用于体验（按钮显隐、路由守卫）；权威鉴权永远在后端 `@PreAuthorize`。

import { perms as site } from '@/domains/site/perms';
import { perms as product } from '@/domains/product/perms';
import { perms as equipment } from '@/domains/equipment/perms';
import { perms as carrier } from '@/domains/carrier/perms';
import { perms as reticle } from '@/domains/reticle/perms';
import { perms as inspection } from '@/domains/inspection/perms';
import { perms as consumable } from '@/domains/consumable/perms';
import { perms as dynamicquery } from '@/domains/dynamicquery/perms';
import { perms as edc } from '@/domains/edc/perms';
import { perms as wiprule } from '@/domains/wiprule/perms';
import { perms as statemodel } from '@/domains/statemodel/perms';
import { perms as namingrule } from '@/domains/namingrule/perms';
import { perms as flow } from '@/domains/flow/perms';
import { perms as reason } from '@/domains/reason/perms';
import { perms as shift } from '@/domains/shift/perms';

export const MDS_PERMS = {
  ...site,
  ...product,
  ...equipment,
  ...carrier,
  ...reticle,
  ...inspection,
  ...consumable,
  ...dynamicquery,
  ...edc,
  ...wiprule,
  ...statemodel,
  ...namingrule,
  ...flow,
  ...reason,
  ...shift,
  // 数据字典：码源在平台 cim-system PermissionCodes（sys:dict:*），MDS 目录入库沿用
  dict: {
    view: 'sys:dict:list',
    save: 'sys:dict:save',
    delete: 'sys:dict:remove',
  },
} as const;

/** 平台管理码（端点在 cim-system，与后端 PermissionCodes 对齐——菜单维护页双闸门之一）。 */
export const SYS = {
  MENU_LIST: 'sys:menu:list',
  MENU_SAVE: 'sys:menu:save',
  MENU_REMOVE: 'sys:menu:remove',
  ROLE_LIST: 'sys:role:list',
  ROLE_GRANT: 'sys:role:grant',
  I18N_SAVE: 'sys:i18n:save',
} as const;
