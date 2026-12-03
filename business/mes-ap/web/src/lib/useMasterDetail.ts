import { useTranslation } from 'react-i18next';
import { useMasterDetail as usePlatformMasterDetail, type DetailMode } from '@cim/data';

/**
 * 「左列表 + 右详情」动线 Hook——MES 薄适配。
 *
 * <p>与 MDS 同款：状态机/脏检查/切行确认全部用平台 {@link usePlatformMasterDetail}，
 * 本文件只注入「文案归属各 ap」的 mes.common.* 键。MES 当前无编辑锁需求，
 * 故不传 lock（订单状态动作走后端状态机，不是通用就地编辑）。</p>
 *
 * <p>⚠️ 脏检查口径：页面必须带 `modeRef !== view` 门 + 进模式时的种子快照，
 * 否则刚进 create/edit 就误弹「放弃修改」（平台 hook 已实踩）。</p>
 */
export type { DetailMode };

export interface MasterDetailOptions<T extends { id: string }> {
  fetchList: (signal?: AbortSignal) => Promise<T[]>;
  remove: (id: string) => Promise<void>;
  filter?: (row: T, keyword: string) => boolean;
  isDirty?: () => boolean;
}

export function useMasterDetail<T extends { id: string }>(opts: MasterDetailOptions<T>) {
  const { t } = useTranslation();
  return usePlatformMasterDetail<T>({
    ...opts,
    texts: {
      discardTitle: t('mes.common.discardTitle'),
      discardText: t('mes.common.discardText'),
      ok: t('mes.common.ok'),
      delete: t('mes.common.delete'),
      confirmDelete: t('mes.common.confirmDelete'),
      deleted: t('mes.common.deleted'),
      batchDeleteConfirm: t('mes.common.batchDeleteConfirm'),
      batchDeleteConfirmText: (n) => t('mes.common.batchDeleteConfirmText', { n }),
      batchResult: (ok, fail) => t('mes.common.batchResult', { ok, fail }),
    },
  });
}
