import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useResource } from '@cim/data';
import { CimButton, DataTable, InlineAlert, Page, Panel, type DataTableColumn } from '@cim/ui';
import { listProjections } from '@/lib/api';
import type { ProjectionView } from '@/types';

/**
 * 执行态投影查询——派工热路径只读本库，不跨 AP。
 * 完整建模数据（flow_xml / 配方 body / ECN）到 MDS 查询，本页不提供也不复制。
 */
export default function ProjectionPage() {
  const { t } = useTranslation();
  const [domain, setDomain] = useState('');
  const [siteCode, setSiteCode] = useState('');
  const [state, setState] = useState('');
  const [applied, setApplied] = useState({ domain: '', siteCode: '', state: '' });

  const res = useResource(
    async ({ signal }) => {
      const params: { domain: string; siteCode?: string; state?: string } = { domain: applied.domain };
      if (applied.siteCode) params.siteCode = applied.siteCode;
      if (applied.state) params.state = applied.state;
      return listProjections(params, { signal });
    },
    { deps: [applied] },
  );

  const columns: Array<DataTableColumn<ProjectionView>> = [
    { key: 'entityCode', titleKey: 'proj.col.entityCode', width: 150 },
    { key: 'name', titleKey: 'proj.col.name', width: 180 },
    { key: 'domain', titleKey: 'proj.col.domain', width: 110 },
    { key: 'siteCode', titleKey: 'proj.col.siteCode', width: 110 },
    { key: 'state', titleKey: 'proj.col.state', width: 110 },
    { key: 'mdsVersion', titleKey: 'proj.col.version', width: 100, align: 'right' },
    { key: 'releaseId', titleKey: 'proj.col.releaseId', width: 160 },
    { key: 'syncedAt', titleKey: 'proj.col.syncedAt', width: 170 },
  ];

  const onQuery = (e: FormEvent) => {
    e.preventDefault();
    setApplied({ domain, siteCode, state });
  };

  return (
    <Page>
      <Panel titleKey="proj.title" subKey="proj.desc">
        <form className="filter-bar" onSubmit={onQuery}>
          <input
            aria-label={t('proj.filter.domain')}
            placeholder={t('proj.filter.domain')}
            value={domain}
            onChange={(e) => setDomain(e.target.value)}
          />
          <input
            aria-label={t('proj.filter.site')}
            placeholder={t('proj.filter.site')}
            value={siteCode}
            onChange={(e) => setSiteCode(e.target.value)}
          />
          <input
            aria-label={t('proj.filter.state')}
            placeholder={t('proj.filter.state')}
            value={state}
            onChange={(e) => setState(e.target.value)}
          />
          <CimButton htmlType="submit" loading={res.loading}>
            {t('proj.filter.query')}
          </CimButton>
        </form>
        {res.error ? (
          <InlineAlert tone="err">{res.error.message}</InlineAlert>
        ) : (
          <DataTable
            rowKey={(row) => row.id}
            columns={columns}
            rows={res.data ?? []}
            loading={res.loading}
            emptyTitleKey="common.empty"
          />
        )}
      </Panel>
    </Page>
  );
}
