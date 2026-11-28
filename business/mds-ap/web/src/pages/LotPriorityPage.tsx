import { useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Can,
  CimButton,
  DataTable,
  EmptyState,
  FormGrid,
  Page,
  Panel,
  useToast,
  type DataTableColumn,
  type FormField,
} from '@cim/ui';
import * as api from '@/lib/mdsApi';
import { MDS_PERMS } from '@/lib/permCodes';
import { useMasterDetail, type DetailMode } from '@/lib/useMasterDetail';
import type { LotPriority } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * 派工优先级等级页（LotPriorityPage）——开批等级字典 + 自动升级规则（V40，GAP-01）。
 *
 * <p>主从结构（{@link useMasterDetail} 统一动线）。score 是 MES/RTD 派工引擎的
 * 第一排序键（越大越优先）；is_default 全局唯一（后端守门，置默认自动清其它）；
 * 升级链 escalateAfterHours + escalateToCode 成对配置（后端校验目标存在且分值更低）。</p>
 */

interface LotPriorityFormState {
  priorityCode: string;
  priorityName: string;
  score: string;
  defaultFlag: boolean;
  escalateAfterHours: string;
  escalateToCode: string;
  enabled: boolean;
}

function formFrom(row: LotPriority | null): LotPriorityFormState {
  return {
    priorityCode: row?.priorityCode ?? '',
    priorityName: row?.priorityName ?? '',
    score: row?.score != null ? String(row.score) : '100',
    defaultFlag: row?.defaultFlag ?? false,
    escalateAfterHours: row?.escalateAfterHours != null ? String(row.escalateAfterHours) : '',
    escalateToCode: row?.escalateToCode ?? '',
    enabled: row?.enabled ?? true,
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

export default function LotPriorityPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [form, setForm] = useState<LotPriorityFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  const md = useMasterDetail<LotPriority>({
    fetchList: (signal) => api.listLotPriorities(undefined, signal),
    remove: (id) => api.deleteLotPriority(id),
    lockType: 'lotPriority',
    filter: (r, kw) =>
      r.priorityCode.toLowerCase().includes(kw) || r.priorityName.toLowerCase().includes(kw),
    isDirty: () => modeRef.current !== 'view' && JSON.stringify(form) !== initialJsonRef.current,
  });
  modeRef.current = md.mode;

  useEffect(() => {
    if (md.mode === 'view') setForm(formFrom(md.selected));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [md.mode, md.selected]);

  const openCreate = () => {
    setForm(formFrom(null));
    initialJsonRef.current = EMPTY_JSON;
    md.enterCreate();
  };

  const openEdit = async (row: LotPriority) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.priorityName.trim()) {
      toast.error(t('mds.common.errNameRequired'));
      return;
    }
    if (form.score === '') {
      toast.error(t('mds.lotp.scoreHint'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        priorityName: form.priorityName.trim(),
        score: Number(form.score),
        defaultFlag: form.defaultFlag,
        escalateAfterHours: form.escalateAfterHours === '' ? null : Number(form.escalateAfterHours),
        escalateToCode: form.escalateToCode.trim() || null,
        enabled: form.enabled,
      };
      const ret =
        md.mode === 'create'
          ? await api.createLotPriority({ priorityCode: form.priorityCode.trim(), ...payload })
          : await api.updateLotPriority(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<LotPriority>>>(
    () => [
      { key: 'priorityCode', titleKey: 'mds.lotp.code', width: 120, mono: true },
      { key: 'priorityName', titleKey: 'mds.lotp.name', width: 180, render: (r) => <span className="flow-name-main">{r.priorityName}</span> },
      { key: 'score', titleKey: 'mds.lotp.score', width: 110 },
      {
        key: 'defaultFlag',
        titleKey: 'mds.lotp.default',
        width: 110,
        render: (r) => (r.defaultFlag ? <span className="flow-status flow-status-active">{t('mds.common.yes')}</span> : '—'),
      },
      { key: 'escalateAfterHours', titleKey: 'mds.lotp.escalateHours', width: 140, render: (r) => (r.escalateAfterHours != null ? `${r.escalateAfterHours} h` : '—') },
      { key: 'escalateToCode', titleKey: 'mds.lotp.escalateTo', width: 130, mono: true, render: (r) => r.escalateToCode ?? '—' },
      {
        key: 'enabled',
        titleKey: 'mds.topo.status',
        width: 90,
        render: (r) => (
          <span className={r.enabled ? 'flow-status flow-status-active' : 'flow-status flow-status-disabled'}>
            {r.enabled ? t('mds.topo.enabled') : t('mds.topo.disabled')}
          </span>
        ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [t],
  );

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MDS_PERMS.lotPriority.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.lotPriority.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  // 升级目标下拉 = 其它启用等级（排除自身）
  const escalateOptions = useMemo(
    () =>
      md.rows
        .filter((r) => r.enabled && r.id !== md.selected?.id)
        .map((r) => ({ value: r.priorityCode, label: `${r.priorityCode} ${r.priorityName}` })),
    [md.rows, md.selected],
  );

  const fields = useMemo<Array<FormField<LotPriorityFormState>>>(
    () => [
      { kind: 'text', key: 'priorityCode', labelKey: 'mds.lotp.code', mono: true, disabled: md.mode !== 'create', required: md.mode === 'create' },
      { kind: 'text', key: 'priorityName', labelKey: 'mds.lotp.name', required: true },
      { kind: 'number', key: 'score', labelKey: 'mds.lotp.score', hintKey: 'mds.lotp.scoreHint', required: true, min: 0 },
      { kind: 'switch', key: 'defaultFlag', labelKey: 'mds.lotp.default' },
      { kind: 'number', key: 'escalateAfterHours', labelKey: 'mds.lotp.escalateHours', hintKey: 'mds.lotp.escalateHoursHint', min: 0, step: 0.5 },
      {
        kind: 'select',
        key: 'escalateToCode',
        labelKey: 'mds.lotp.escalateTo',
        hintKey: 'mds.lotp.escalateToHint',
        allowClear: true,
        options: escalateOptions,
      },
      { kind: 'switch', key: 'enabled', labelKey: 'mds.topo.status' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, escalateOptions],
  );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<LotPriority>
          titleKey="mds.lotp.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.lotp.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.lotPriority.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.lotPriority.delete}>
              <CimButton
                size="small"
                danger
                disabled={!md.checkedKeys.length}
                onClick={() => void md.doBatchDelete()}
              >
                {t('mds.common.batchDelete')}
                {md.checkedKeys.length ? ` (${md.checkedKeys.length})` : ''}
              </CimButton>
            </Can>
          }
          onRefresh={md.res.refresh}
          selectedKeys={md.checkedKeys}
          onSelectionChange={md.setCheckedKeys}
          onRowClick={(r) => void md.onRowClick(r)}
          rowClassName={(r) => (r.id === md.selectedId ? 'row-selected' : '')}
        />

        <Panel className="op-detail">
          {!md.selected && md.mode !== 'create' ? (
            <EmptyState titleKey="mds.common.selectHint" />
          ) : (
            <div className="op-detail-body">
              <div className="op-detail-head">
                {md.mode === 'create' ? (
                  <h3 className="op-detail-title">{t('mds.lotp.createTitle')}</h3>
                ) : (
                  <>
                    <h3 className="op-detail-title">{md.selected!.priorityCode}</h3>
                    {md.selected!.defaultFlag && (
                      <span className="flow-status flow-status-active">{t('mds.lotp.default')}</span>
                    )}
                  </>
                )}
                {md.mode === 'edit' && <span className="op-editing-badge">{t('mds.common.editing')}</span>}
                <div className="op-detail-actions">
                  {md.mode === 'view' && headerActions}
                  {(md.mode === 'edit' || md.mode === 'create') && (
                    <>
                      <CimButton type="primary" size="small" disabled={md.busy} onClick={() => void save()}>
                        {t('mds.common.save')}
                      </CimButton>
                      <CimButton size="small" onClick={md.backToView}>
                        {t('mds.common.cancel')}
                      </CimButton>
                    </>
                  )}
                </div>
              </div>

              <FormGrid
                fields={fields}
                value={form}
                disabled={md.mode === 'view'}
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<LotPriorityFormState>) }))}
                columns={2}
              />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
