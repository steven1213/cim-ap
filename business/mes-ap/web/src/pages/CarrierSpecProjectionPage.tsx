import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useResource } from '@cim/data';
import { Can, DataTable, Page, type DataTableColumn } from '@cim/ui';
import * as api from '@/lib/api';
import { MES_PERMS } from '@/lib/permCodes';
import type { CarrierSpecView } from '@/types';

/**
 * 载具规格投影（CarrierSpecProjectionPage）——MDS 规格经
 * {@code mds.carrier.spec.changed} 单向投影的<b>只读视图</b>（V7，载具管理设计 v2 §7）。
 *
 * <p>阈值三列是实时值不是快照：MDS 调整后随事件更新，绑定守门立即生效；
 * 规格维护（增删改/启停）在 MDS 载具规格页，本页不提供任何写操作。</p>
 */

function statusClass(state: string | null): string {
  return state === 'ACTIVE' ? 'flow-status flow-status-active' : 'flow-status flow-status-disabled';
}

export default function CarrierSpecProjectionPage() {
  const { t } = useTranslation();
  const [keyword, setKeyword] = useState('');
  const res = useResource(({ signal }) => api.listCarrierSpecs(undefined, { signal: signal ?? undefined }));

  const rows = useMemo(() => {
    const kw = keyword.trim().toLowerCase();
    const all = res.data ?? [];
    if (!kw) return all;
    return all.filter(
      (r) => r.specCode.toLowerCase().includes(kw) || (r.specName ?? '').toLowerCase().includes(kw),
    );
  }, [res.data, keyword]);

  const columns = useMemo<Array<DataTableColumn<CarrierSpecView>>>(
    () => [
      { key: 'specCode', titleKey: 'carrierSpec.col.code', width: 130, mono: true },
      { key: 'specName', titleKey: 'carrierSpec.col.name', width: 220, ellipsis: true },
      { key: 'carrierType', titleKey: 'carrierSpec.col.type', width: 120, render: (r) => r.carrierType ?? '—' },
      { key: 'waferSize', titleKey: 'carrierSpec.col.size', width: 80, render: (r) => (r.waferSize ? `${r.waferSize}"` : '—') },
      { key: 'capacity', titleKey: 'carrierSpec.col.capacity', width: 80, align: 'right', render: (r) => r.capacity ?? '—' },
      { key: 'cleanLimit', titleKey: 'carrierSpec.col.cleanLimit', width: 105, align: 'right', render: (r) => r.cleanLimit ?? t('carrier.threshold.unlimited') },
      { key: 'useCountLimit', titleKey: 'carrierSpec.col.useLimit', width: 120, align: 'right', render: (r) => r.useCountLimit ?? t('carrier.threshold.unlimited') },
      { key: 'usageTimeLimitMinutes', titleKey: 'carrierSpec.col.timeLimit', width: 125, align: 'right', render: (r) => r.usageTimeLimitMinutes ?? t('carrier.threshold.unlimited') },
      {
        key: 'state', titleKey: 'carrierSpec.col.state', width: 100,
        render: (r) => <span className={statusClass(r.state)}>{r.state ?? '—'}</span>,
      },
      { key: 'mdsVersion', titleKey: 'carrierSpec.col.version', width: 100, align: 'right' },
      { key: 'syncedAt', titleKey: 'carrierSpec.col.syncedAt', width: 170, render: (r) => r.syncedAt?.slice(0, 19) ?? '—' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [t],
  );

  return (
    <Page>
      <DataTable<CarrierSpecView>
        titleKey="carrierSpec.title"
        subKey="carrierSpec.desc"
        columns={columns}
        rows={rows}
        rowKey={(r) => r.id}
        loading={res.loading}
        error={res.error?.message ?? null}
        onRetry={res.refresh}
        search={{ value: keyword, onChange: setKeyword, placeholderKey: 'carrierSpec.search' }}
        headActions={
          <Can perm={MES_PERMS.carrierSpec.view}>
            <span className="dim" />
          </Can>
        }
        onRefresh={res.refresh}
        emptyTitleKey="common.empty"
      />
    </Page>
  );
}
