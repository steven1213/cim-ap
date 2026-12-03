import { useTranslation } from 'react-i18next';
import { useResource } from '@cim/data';
import { InlineAlert, KpiCard, KpiGrid, Panel, Page, CimButton } from '@cim/ui';
import { listProjections } from '@/lib/api';

/**
 * 工作台——执行态概览。
 *
 * <p>只查投影表（MES 本地库），不跨 AP；KPI 由一次查询派生，避免多次往返。
 * domain 传空串查全量（后端 ProjectionController 的 domain 为必填，空串即「不过滤」由仓储按约定处理；
 * 若后续收紧为非空，此处改为默认 'FLOW'）。</p>
 */
export default function DashboardPage() {
  const { t } = useTranslation();
  const res = useResource(async ({ signal }) => {
    const rows = await listProjections({ domain: '' }, { signal });
    const domains = new Set(rows.map((r) => r.domain));
    const lastSync = rows.reduce<string | null>(
      (acc, r) => (!acc || (r.syncedAt && r.syncedAt > acc) ? r.syncedAt : acc),
      null,
    );
    return { rows: rows.length, domains: domains.size, lastSync };
  });

  const data = res.data;
  return (
    <Page>
      <Panel
        titleKey="dash.title"
        actions={
          <CimButton size="small" onClick={res.refresh} loading={res.loading}>
            {t('common.refresh')}
          </CimButton>
        }
      >
        <p className="sso-relay-hint">{t('dash.intro')}</p>
        {res.error ? (
          <InlineAlert tone="err">{res.error.message}</InlineAlert>
        ) : (
          <KpiGrid>
            <KpiCard label={t('dash.kpi.projectionRows')} value={data?.rows ?? '—'} />
            <KpiCard label={t('dash.kpi.domains')} value={data?.domains ?? '—'} />
            <KpiCard
              label={t('dash.kpi.lastSync')}
              value={data?.lastSync ? data.lastSync.replace('T', ' ').slice(0, 19) : '—'}
            />
          </KpiGrid>
        )}
      </Panel>
    </Page>
  );
}
