import { useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useResource } from '@cim/data';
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
import * as api from '@/lib/api';
import { MES_PERMS } from '@/lib/permCodes';
import { useMasterDetail, type DetailMode } from '@/lib/useMasterDetail';
import type { LotEventView, LotView } from '@/types';

/**
 * 批次（LotPage）——与 MDS/MES 各管理页同一套「左列表 + 右详情」动线。
 *
 * <p>只能从已发工工单拆批；累计占用不得超工单已发工数、排程须落在工单窗口内，
 * 作废留 CANCELLED 轨迹并把占用数量退回工单——守门全在后端，本页只做交互。</p>
 */

interface LotFormState {
  workOrderNo: string;
  qty: string;
  lotType: string;
  carrierId: string;
  slotCount: string;
  scheduledStart: string;
  scheduledEnd: string;
}

function emptyForm(workOrderNo = ''): LotFormState {
  return { workOrderNo, qty: '', lotType: 'PRODUCTION', carrierId: '', slotCount: '',
    scheduledStart: '', scheduledEnd: '' };
}

function formFrom(row: LotView | null): LotFormState {
  return {
    workOrderNo: row?.workOrderNo ?? '',
    qty: row?.qty != null ? String(row.qty) : '',
    lotType: row?.lotType ?? 'PRODUCTION',
    carrierId: row?.carrierId ?? '',
    slotCount: row?.slotCount != null ? String(row.slotCount) : '',
    scheduledStart: row?.scheduledStartAt?.slice(0, 16) ?? '',
    scheduledEnd: row?.scheduledEndAt?.slice(0, 16) ?? '',
  };
}

function statusClass(status: string): string {
  const map: Record<string, string> = {
    CREATED: 'flow-status-created', RELEASED: 'flow-status-released', RUNNING: 'flow-status-running',
    HOLD: 'flow-status-frozen', COMPLETED: 'flow-status-completed', CANCELLED: 'flow-status-cancelled',
  };
  return `flow-status ${map[status] ?? 'flow-status-pending'}`;
}

export default function LotPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const [form, setForm] = useState<LotFormState>(() => emptyForm());
  const initialJsonRef = useRef(JSON.stringify(emptyForm()));
  const modeRef = useRef<DetailMode>('view');
  const [actionBusy, setActionBusy] = useState(false);
  const [events, setEvents] = useState<LotEventView[]>([]);

  const woRes = useResource(({ signal }) => api.listWorkOrders(undefined, { signal: signal ?? undefined }));
  const releasable = useMemo(
    () => (woRes.data ?? []).filter((w) => w.status === 'RELEASED' || w.status === 'RUNNING'),
    [woRes.data],
  );

  const md = useMasterDetail<LotView>({
    fetchList: (signal) => api.listLots(undefined, { signal: signal ?? undefined }),
    remove: async () => {}, // 批次无删除动作：作废是状态机动作，不是物理删除
    filter: (r, kw) =>
      r.lotNo.toLowerCase().includes(kw) ||
      (r.workOrderNo ?? '').toLowerCase().includes(kw) ||
      (r.carrierId ?? '').toLowerCase().includes(kw),
    isDirty: () => modeRef.current !== 'view' && JSON.stringify(form) !== initialJsonRef.current,
  });
  modeRef.current = md.mode;

  const loadEvents = (lotNo: string) => {
    api.listLotEvents(lotNo)
      .then((rows) => setEvents(rows))
      .catch(() => setEvents([]));
  };

  useEffect(() => {
    if (md.mode === 'view') {
      setForm(formFrom(md.selected));
      setEvents([]);
      if (md.selected) loadEvents(md.selected.lotNo);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [md.mode, md.selected]);

  const openCreate = () => {
    const seed = emptyForm(releasable[0]?.workOrderNo ?? '');
    setForm(seed);
    initialJsonRef.current = JSON.stringify(seed);
    md.enterCreate();
  };

  const save = async () => {
    if (!form.workOrderNo || !form.qty || Number(form.qty) <= 0) {
      toast.error(t('lot.form.invalid'));
      return;
    }
    if (Boolean(form.scheduledStart) !== Boolean(form.scheduledEnd)
        || (form.scheduledStart && form.scheduledStart >= form.scheduledEnd)) {
      toast.error(t('lot.form.windowInvalid'));
      return;
    }
    md.setBusy(true);
    try {
      const ret = await api.createLot({
        workOrderNo: form.workOrderNo,
        qty: Number(form.qty),
        lotType: form.lotType as api.CreateLotInput['lotType'],
        carrierId: form.carrierId.trim() || undefined,
        slotCount: form.slotCount === '' ? undefined : Number(form.slotCount),
        scheduledStart: form.scheduledStart || undefined,
        scheduledEnd: form.scheduledEnd || undefined,
      });
      toast.success(t('mes.common.created'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const act = async (fn: () => Promise<unknown>, okKey: string) => {
    setActionBusy(true);
    try {
      await fn();
      toast.success(t(okKey));
      md.res.refresh();
      if (md.selected) loadEvents(md.selected.lotNo);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      setActionBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<LotView>>>(
    () => [
      { key: 'lotNo', titleKey: 'lot.col.no', width: 180, mono: true },
      { key: 'workOrderNo', titleKey: 'lot.col.workOrder', width: 160, mono: true },
      { key: 'qty', titleKey: 'lot.col.qty', width: 100, align: 'right' },
      { key: 'lotType', titleKey: 'lot.col.type', width: 120 },
      { key: 'carrierId', titleKey: 'lot.col.carrier', width: 130, mono: true },
      {
        key: 'status', titleKey: 'lot.col.status', width: 110,
        render: (r) => <span className={statusClass(r.status)}>{r.status}</span>,
      },
    ],
    [t],
  );

  const fields = useMemo<Array<FormField<LotFormState>>>(
    () => [
      {
        kind: 'select', key: 'workOrderNo', labelKey: 'lot.form.workOrder', required: md.mode === 'create',
        disabled: md.mode !== 'create',
        options: releasable.map((w) => ({ value: w.workOrderNo, label: `${w.workOrderNo} · 已发 ${w.qtyReleased}` })),
      },
      { kind: 'number', key: 'qty', labelKey: 'lot.form.qty', min: 0.0001, step: 1,
        required: md.mode === 'create', disabled: md.mode !== 'create' },
      {
        kind: 'select', key: 'lotType', labelKey: 'lot.form.type', disabled: md.mode !== 'create',
        options: ['PRODUCTION', 'ENGINEERING', 'MONITOR', 'DUMMY'].map((v) => ({ value: v, label: v })),
      },
      { kind: 'text', key: 'carrierId', labelKey: 'lot.form.carrier', mono: true, disabled: md.mode !== 'create' },
      { kind: 'number', key: 'slotCount', labelKey: 'lot.form.slotCount', min: 0, step: 1, disabled: md.mode !== 'create' },
      { kind: 'datetime', key: 'scheduledStart', labelKey: 'lot.form.scheduledStart', disabled: md.mode !== 'create' },
      { kind: 'datetime', key: 'scheduledEnd', labelKey: 'lot.form.scheduledEnd', disabled: md.mode !== 'create' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, releasable, t],
  );

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MES_PERMS.lot.release}>
        <CimButton type="primary" size="small" disabled={md.selected.status !== 'CREATED' || actionBusy}
          onClick={() => void act(() => api.releaseLot(md.selected!.lotNo), 'lot.action.released')}>
          {t('lot.action.release')}
        </CimButton>
      </Can>
      <Can perm={MES_PERMS.lot.cancel}>
        <CimButton size="small" danger
          disabled={['COMPLETED', 'CANCELLED'].includes(md.selected.status) || actionBusy}
          onClick={() => void act(() => api.cancelLot(md.selected!.lotNo), 'lot.action.cancelled')}>
          {t('lot.action.cancel')}
        </CimButton>
      </Can>
    </>
  ) : null;

  return (
    <Page>
      <div className="op-layout">
        <DataTable<LotView>
          titleKey="lot.title"
          subKey="lot.desc"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'lot.search' }}
          actions={
            <Can perm={MES_PERMS.lot.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>{t('mes.common.create')}</CimButton>
            </Can>
          }
          onRefresh={md.res.refresh}
          onRowClick={(r) => void md.onRowClick(r)}
          rowClassName={(r) => (r.id === md.selectedId ? 'row-selected' : '')}
          emptyTitleKey="common.empty"
        />

        <Panel className="op-detail">
          {!md.selected && md.mode !== 'create' ? (
            <EmptyState titleKey="mes.common.selectHint" />
          ) : (
            <div className="op-detail-body">
              <div className="op-detail-head">
                {md.mode === 'create' ? (
                  <h3 className="op-detail-title">{t('lot.createTitle')}</h3>
                ) : (
                  <>
                    <h3 className="op-detail-title">{md.selected!.lotNo}</h3>
                    <span className={statusClass(md.selected!.status)}>{md.selected!.status}</span>
                    <span className="dim">{md.selected!.workOrderNo}</span>
                  </>
                )}
                {md.mode === 'edit' && <span className="op-editing-badge">{t('mes.common.editing')}</span>}
                <div className="op-detail-actions">
                  {md.mode === 'view' && headerActions}
                  {(md.mode === 'edit' || md.mode === 'create') && (
                    <>
                      <CimButton type="primary" size="small" disabled={md.busy} onClick={() => void save()}>
                        {t('mes.common.save')}
                      </CimButton>
                      <CimButton size="small" onClick={md.backToView}>{t('mes.common.cancel')}</CimButton>
                    </>
                  )}
                </div>
              </div>

              <FormGrid
                fields={fields}
                value={form}
                disabled={md.mode === 'view'}
                onChange={(patch: Record<string, unknown>) =>
                  setForm((f) => ({ ...f, ...(patch as Partial<LotFormState>) }))
                }
                columns={2}
              />

              {md.mode === 'view' && md.selected && (
                <div className="pf-bind-section">
                  <h4 className="ov-section">{t('lot.section.events')}</h4>
                  {events.length === 0 ? (
                    <p className="dim">{t('common.empty')}</p>
                  ) : (
                    events.map((e) => (
                      <div key={e.id} className="filter-bar">
                        <span className="mono">{e.eventType}</span>
                        <span className="dim">{e.fromStatus ?? '—'} → {e.toStatus ?? '—'}</span>
                        <span>{e.qtyDelta}</span>
                        <span className="dim">{e.occurredAt.slice(0, 19)}</span>
                      </div>
                    ))
                  )}
                </div>
              )}
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
