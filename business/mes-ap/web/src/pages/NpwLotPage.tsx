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
 * NPW 批次（NpwLotPage）——非产品片走独立数量账，但沿用 MDS/MES 的「左列表 + 右详情」动线。
 *
 * <p>与产品批次共用 Lot 表与履历，但不挂工单、不占生产订单数量、不回传 ERP：
 * 建批从片源批次扣可用片数，作废留 CANCELLED 轨迹并归还片源。守门全在后端。</p>
 */

interface NpwFormState {
  sourceLotNo: string;
  qty: string;
  npwType: string;
  triggerType: string;
  requester: string;
  purpose: string;
  equipmentId: string;
  chamberId: string;
  recipeId: string;
  recipeVersion: string;
  carrierId: string;
  slotCount: string;
}

function emptyForm(sourceLotNo = ''): NpwFormState {
  return {
    sourceLotNo, qty: '', npwType: 'MONITOR', triggerType: 'MANUAL',
    requester: '', purpose: '', equipmentId: '', chamberId: '',
    recipeId: '', recipeVersion: '', carrierId: '', slotCount: '',
  };
}

function formFrom(row: LotView | null): NpwFormState {
  return {
    sourceLotNo: row?.sourceLotNo ?? '',
    qty: row?.qty != null ? String(row.qty) : '',
    npwType: row?.npwType ?? 'MONITOR',
    triggerType: row?.triggerType ?? 'MANUAL',
    requester: row?.requester ?? '',
    purpose: row?.purpose ?? '',
    equipmentId: row?.equipmentId ?? '',
    chamberId: row?.chamberId ?? '',
    recipeId: row?.recipeId ?? '',
    recipeVersion: row?.recipeVersion ?? '',
    carrierId: row?.carrierId ?? '',
    slotCount: row?.slotCount != null ? String(row.slotCount) : '',
  };
}

function statusClass(status: string): string {
  const map: Record<string, string> = {
    CREATED: 'flow-status-created', RELEASED: 'flow-status-released',
    RUNNING: 'flow-status-running', CANCELLED: 'flow-status-cancelled',
  };
  return `flow-status ${map[status] ?? 'flow-status-pending'}`;
}

export default function NpwLotPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const [form, setForm] = useState<NpwFormState>(() => emptyForm());
  const initialJsonRef = useRef(JSON.stringify(emptyForm()));
  const modeRef = useRef<DetailMode>('view');
  const [actionBusy, setActionBusy] = useState(false);
  const [events, setEvents] = useState<LotEventView[]>([]);

  const sourceRes = useResource(({ signal }) => api.listNpwSources({ signal: signal ?? undefined }));
  const sources = useMemo(
    () => (sourceRes.data ?? []).filter((s) => s.status === 'AVAILABLE' && s.qtyAvailable > 0),
    [sourceRes.data],
  );

  const md = useMasterDetail<LotView>({
    fetchList: (signal) => api.listNpwLots({ signal: signal ?? undefined }),
    remove: async () => {}, // NPW 批次无物理删除：作废是状态机动作
    filter: (r, kw) =>
      r.lotNo.toLowerCase().includes(kw) ||
      (r.sourceLotNo ?? '').toLowerCase().includes(kw) ||
      (r.carrierId ?? '').toLowerCase().includes(kw),
    isDirty: () => modeRef.current !== 'view' && JSON.stringify(form) !== initialJsonRef.current,
  });
  modeRef.current = md.mode;

  const loadEvents = (lotNo: string) => {
    api.listNpwLotEvents(lotNo)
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
    const seed = emptyForm(sources[0]?.sourceLotNo ?? '');
    setForm(seed);
    initialJsonRef.current = JSON.stringify(seed);
    md.enterCreate();
  };

  const save = async () => {
    if (!form.sourceLotNo || !form.qty || Number(form.qty) <= 0) {
      toast.error(t('npw.form.invalid'));
      return;
    }
    md.setBusy(true);
    try {
      const ret = await api.createNpwLot({
        sourceLotNo: form.sourceLotNo,
        qty: Number(form.qty),
        npwType: form.npwType as api.CreateNpwLotInput['npwType'],
        triggerType: form.triggerType as api.CreateNpwLotInput['triggerType'],
        requester: form.requester.trim() || undefined,
        purpose: form.purpose.trim() || undefined,
        equipmentId: form.equipmentId.trim() || undefined,
        chamberId: form.chamberId.trim() || undefined,
        recipeId: form.recipeId.trim() || undefined,
        recipeVersion: form.recipeVersion.trim() || undefined,
        carrierId: form.carrierId.trim() || undefined,
        slotCount: form.slotCount === '' ? undefined : Number(form.slotCount),
      });
      toast.success(t('mes.common.created'));
      md.saved(ret.id);
      sourceRes.refresh();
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
      sourceRes.refresh();
      if (md.selected) loadEvents(md.selected.lotNo);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      setActionBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<LotView>>>(
    () => [
      { key: 'lotNo', titleKey: 'npw.col.no', width: 180, mono: true },
      { key: 'sourceLotNo', titleKey: 'npw.col.source', width: 160, mono: true },
      { key: 'npwType', titleKey: 'npw.col.type', width: 130 },
      { key: 'qty', titleKey: 'npw.col.qty', width: 90, align: 'right' },
      { key: 'equipmentId', titleKey: 'npw.col.equipment', width: 140, mono: true },
      { key: 'npwStage', titleKey: 'npw.col.stage', width: 130 },
      {
        key: 'status', titleKey: 'npw.col.status', width: 110,
        render: (r) => <span className={statusClass(r.status)}>{r.status}</span>,
      },
    ],
    [t],
  );

  const fields = useMemo<Array<FormField<NpwFormState>>>(
    () => [
      {
        kind: 'select', key: 'sourceLotNo', labelKey: 'npw.form.source', required: md.mode === 'create',
        disabled: md.mode !== 'create',
        options: sources.map((s) => ({
          value: s.sourceLotNo,
          label: `${s.sourceLotNo} · 可用 ${s.qtyAvailable} ${s.uom}`,
        })),
      },
      { kind: 'number', key: 'qty', labelKey: 'npw.form.qty', min: 0.0001, step: 1,
        required: md.mode === 'create', disabled: md.mode !== 'create' },
      {
        kind: 'select', key: 'npwType', labelKey: 'npw.form.type', disabled: md.mode !== 'create',
        options: ['MONITOR', 'FURNACE_MONITOR', 'SEASON', 'DUMMY', 'SOURCE'].map((v) => ({ value: v, label: v })),
      },
      {
        kind: 'select', key: 'triggerType', labelKey: 'npw.form.trigger', disabled: md.mode !== 'create',
        options: ['MANUAL', 'DAILY_MONITOR', 'WITH_WAFER', 'IDLE_SEASON', 'RECIPE_CHANGE', 'FILLER']
          .map((v) => ({ value: v, label: v })),
      },
      { kind: 'text', key: 'requester', labelKey: 'npw.form.requester', disabled: md.mode !== 'create' },
      { kind: 'text', key: 'purpose', labelKey: 'npw.form.purpose', disabled: md.mode !== 'create' },
      { kind: 'text', key: 'equipmentId', labelKey: 'npw.form.equipment', mono: true, disabled: md.mode !== 'create' },
      { kind: 'text', key: 'chamberId', labelKey: 'npw.form.chamber', mono: true, disabled: md.mode !== 'create' },
      { kind: 'text', key: 'recipeId', labelKey: 'npw.form.recipe', mono: true, disabled: md.mode !== 'create' },
      { kind: 'text', key: 'recipeVersion', labelKey: 'npw.form.recipeVersion', disabled: md.mode !== 'create' },
      { kind: 'text', key: 'carrierId', labelKey: 'npw.form.carrier', mono: true, disabled: md.mode !== 'create' },
      { kind: 'number', key: 'slotCount', labelKey: 'npw.form.slotCount', min: 0, step: 1, disabled: md.mode !== 'create' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, sources, t],
  );

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MES_PERMS.npwLot.release}>
        <CimButton type="primary" size="small" disabled={md.selected.status !== 'CREATED' || actionBusy}
          onClick={() => void act(() => api.releaseNpwLot(md.selected!.lotNo), 'npw.action.released')}>
          {t('npw.action.release')}
        </CimButton>
      </Can>
      <Can perm={MES_PERMS.npwLot.cancel}>
        <CimButton size="small" danger
          disabled={md.selected.status !== 'CREATED' || actionBusy}
          onClick={() => void act(() => api.cancelNpwLot(md.selected!.lotNo), 'npw.action.cancelled')}>
          {t('npw.action.cancel')}
        </CimButton>
      </Can>
    </>
  ) : null;

  return (
    <Page>
      <div className="op-layout">
        <DataTable<LotView>
          titleKey="npw.title"
          subKey="npw.desc"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'npw.search' }}
          actions={
            <Can perm={MES_PERMS.npwLot.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>{t('mes.common.create')}</CimButton>
            </Can>
          }
          onRefresh={() => { md.res.refresh(); sourceRes.refresh(); }}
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
                  <h3 className="op-detail-title">{t('npw.createTitle')}</h3>
                ) : (
                  <>
                    <h3 className="op-detail-title">{md.selected!.lotNo}</h3>
                    <span className={statusClass(md.selected!.status)}>{md.selected!.status}</span>
                    <span className="dim">{md.selected!.sourceLotNo}</span>
                  </>
                )}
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
                  setForm((f) => ({ ...f, ...(patch as Partial<NpwFormState>) }))
                }
                columns={2}
              />

              {md.mode === 'view' && (
                <div className="pf-bind-section">
                  <h4 className="ov-section">{t('npw.section.sources')}</h4>
                  {(sourceRes.data ?? []).length === 0 ? (
                    <p className="dim">{t('common.empty')}</p>
                  ) : (
                    (sourceRes.data ?? []).map((s) => (
                      <div key={s.id} className="filter-bar">
                        <span className="mono">{s.sourceLotNo}</span>
                        <span className="dim">{s.npwType} · {s.bank}</span>
                        <span>{s.qtyAvailable} / {s.qtyTotal} {s.uom}</span>
                        <span className="dim">{s.status}</span>
                      </div>
                    ))
                  )}
                </div>
              )}

              {md.mode === 'view' && md.selected && (
                <div className="pf-bind-section">
                  <h4 className="ov-section">{t('npw.section.events')}</h4>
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
