// 数据字典 API（平台 sys_dict，端点在根路径 /sys/**，不带 /api/v1 前缀）。
//
// ⚠️ 平台控制器（cim-system）不走 /api/v1 前缀（各 ap 业务控制器自带前缀），
// 必须用 root* 系列（裸 axios，baseURL=''）；用 get() 会被拼成 /api/v1/sys/** → 404。
import { httpClient } from '@/lib/api';
import type { DictInfo, DictItem, DictPayload, DictItemPayload } from '@/types';

/** 字典项原始结构（SysDictItem：itemKey=落库值，itemValue=显示文案）。 */
export interface DictItemRaw {
  itemKey: string;
  itemValue: string | null;
  i18nCode: string | null;
}

/** 按字典码取启用明细（分类字段下拉用；公共端点无鉴权）。 */
export function fetchDictItems(code: string, signal?: AbortSignal): Promise<DictItemRaw[]> {
  return httpClient.rootGet<DictItemRaw[]>(
    `/sys/dicts/code/${encodeURIComponent(code)}/items`,
    undefined,
    { signal },
  );
}

// ---- 字典管理（管理页用；读 sys:dict:list / 写 sys:dict:save / 删 sys:dict:remove）----

export function listDicts(signal?: AbortSignal): Promise<DictInfo[]> {
  return httpClient.rootGet<DictInfo[]>('/sys/dicts', undefined, { signal });
}

export function createDict(payload: DictPayload): Promise<DictInfo> {
  return httpClient.rootPost<DictInfo>('/sys/dicts', payload);
}

/** 更新字典（code 不可改，后端忽略）。 */
export function updateDict(id: string, payload: Partial<DictPayload>): Promise<DictInfo> {
  return httpClient.rootPut<DictInfo>('/sys/dicts', { id, ...payload });
}

export function deleteDict(id: string): Promise<void> {
  return httpClient.rootDel<void>(`/sys/dicts/${encodeURIComponent(id)}`);
}

/** 某字典的全量明细（含停用；与下拉用 fetchDictItems 的「仅启用」口径不同）。 */
export function listDictItems(dictId: string, signal?: AbortSignal): Promise<DictItem[]> {
  return httpClient.rootGet<DictItem[]>(
    `/sys/dicts/${encodeURIComponent(dictId)}/items`,
    undefined,
    { signal },
  );
}

export function createDictItem(dictId: string, payload: DictItemPayload): Promise<DictItem> {
  return httpClient.rootPost<DictItem>(`/sys/dicts/${encodeURIComponent(dictId)}/items`, payload);
}

export function updateDictItem(
  dictId: string,
  id: string,
  payload: Partial<DictItemPayload>,
): Promise<DictItem> {
  return httpClient.rootPut<DictItem>(
    `/sys/dicts/${encodeURIComponent(dictId)}/items/${encodeURIComponent(id)}`,
    payload,
  );
}

export function deleteDictItem(dictId: string, id: string): Promise<void> {
  return httpClient.rootDel<void>(
    `/sys/dicts/${encodeURIComponent(dictId)}/items/${encodeURIComponent(id)}`,
  );
}
