import { useTranslation } from 'react-i18next';
import { useMasterDetail as usePlatformMasterDetail } from '@cim/data';
import * as api from '@/lib/mdsApi';
import type { LocationType } from '@/lib/mdsApi';

/** 右详情四态中的三态（简单主数据无复制动作，copy 仅工序库页面自持）。 */
export type { DetailMode } from '@cim/data';

export interface MasterDetailOptions<T extends { id: string }> {
  /** 拉取列表（keyword 由页面侧 filter 客户端过滤，或后端自行处理）。 */
  fetchList: (signal?: AbortSignal) => Promise<T[]>;
  /** 单条删除（批量删除循环复用）。 */
  remove: (id: string) => Promise<void>;
  /** 编辑锁类型；无锁域不传。编辑抢锁、取消/切换/卸载显式释放，保存由后端同事务清锁。 */
  lockType?: LocationType;
  /** 客户端关键字过滤（列表 API 不支持 keyword 的域）。 */
  filter?: (row: T, keyword: string) => boolean;
  /** 页面侧脏检查（有未保存修改时切行需确认放弃）。 */
  isDirty?: () => boolean;
}

/**
 * 「左列表 + 右详情」动线 Hook——MDS 薄适配：平台 {@link usePlatformMasterDetail}
 * 状态机 + MDS 编辑锁端点（mdsApi）+ mds.common.* 文案。页面签名不变。
 */
export function useMasterDetail<T extends { id: string }>(opts: MasterDetailOptions<T>) {
  const { t } = useTranslation();
  return usePlatformMasterDetail<T>({
    fetchList: opts.fetchList,
    remove: opts.remove,
    filter: opts.filter,
    isDirty: opts.isDirty,
    lock: opts.lockType
      ? { claim: (id) => api.claimLock(opts.lockType!, id), release: (id) => api.releaseLock(opts.lockType!, id) }
      : undefined,
    texts: {
      discardTitle: t('mds.common.discardTitle'),
      discardText: t('mds.common.discardText'),
      ok: t('mds.common.ok'),
      delete: t('mds.common.delete'),
      confirmDelete: t('mds.common.confirmDelete'),
      deleted: t('mds.common.deleted'),
      batchDeleteConfirm: t('mds.common.batchDeleteConfirm'),
      batchDeleteConfirmText: (n) => t('mds.common.batchDeleteConfirmText', { n }),
      batchResult: (ok, fail) => t('mds.common.batchResult', { ok, fail }),
    },
  });
}
