// MDS 前端领域类型 —— R4 起本文件只保留**平台级**类型（MeDto / 编辑锁 / 数据字典），
// 各域类型在 `src/domains/<域>/types.ts` 自声明（与后端 MdsDomainModule SPI 同哲学），
// 此处桶导出维持 39 个页面的 `import ... from '@/types'` 不变。
// 加域 = 建域 types 文件 + 本文件 1 行桶导出；后端改了 record 字段这里必须同步（跨语言靠人）。

export * from './domains/carrier/types';
export * from './domains/consumable/types';
export * from './domains/dynamicquery/types';
export * from './domains/equipment/types';
export * from './domains/flow/types';
export * from './domains/inspection/types';
export * from './domains/namingrule/types';
export * from './domains/product/types';
export * from './domains/reason/types';
export * from './domains/reticle/types';
export * from './domains/shift/types';
export * from './domains/site/types';
export * from './domains/statemodel/types';
export * from './domains/wiprule/types';

// ---------------------------------------------------------------- 平台级
// MDS 前端领域类型：与后端 `SiteAdminService.*View` / `MeController.MeDto` 一一对应。
// 后端改了 record 字段这里必须同步（TS 只能保证前端自身一致，跨语言靠人）。

export interface MeDto {
  userId: string | null;
  username: string | null;
  tenantId: string | null;
  roles: string[];
  permissions: string[];
}


export interface LockState {
  occupied: boolean;
  occupiedBy: string | null;
  occupiedAt: string | null;
}


// ---------------------------------------------------------------- 数据字典（平台 sys_dict）

export interface DictInfo {
  id: string;
  code: string;
  name: string | null;
  status: 'ENABLED' | 'DISABLED';
  isSystem: boolean;
  description: string | null;
}


export interface DictItem {
  id: string;
  dictId: string;
  itemKey: string;
  i18nCode: string | null;
  itemValue: string | null;
  sortNo: number | null;
  status: 'ENABLED' | 'DISABLED';
  isSystem: boolean;
}


export interface DictPayload {
  code: string;
  name?: string | null;
  isSystem?: boolean;
  status?: 'ENABLED' | 'DISABLED';
  description?: string | null;
}


export interface DictItemPayload {
  itemKey: string;
  itemValue?: string | null;
  i18nCode?: string | null;
  sortNo?: number | null;
  status?: 'ENABLED' | 'DISABLED';
  isSystem?: boolean;
}

