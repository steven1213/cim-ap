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
import type { CarrierEventView, CarrierSpecView, CarrierView } from '@/types';

/**
 * 载具台账（CarrierPage）——逐台载具生命周期唯一权威（V7，载具管理设计 v2 §7）。
 *
 * <p>「左列表 + 右详情」主从动线。批量创建弹层（规格选型=ACTIVE 投影、编号
 * {前缀}{规格码}-{5位流水}）；详情侧展示规格实时投影与寿命进度（清洗次数/周期
 * 绑定次数/周期使用时长，阈值随 MDS 事件即时生效），生命周期动作按钮按状态机
 * 显隐；履历只追加不可涂改。绑定入口在载具页（设计 §6：选批次+确认，Lot 页
 * 只读显示载具号），容量/阈值校验在后端写锁事务内。</p>
 */

interface BatchFormState {
  specCode: string;
  quantity: string;
  prefix: string;
}

interface BindFormState {
  lotNo: string;
}

const EMPTY_BATCH = JSON.stringify({ specCode: '', quantity: '', prefix: '' });
const EMPTY_BIND = JSON.stringify({ lotNo: '' });

function statusClass(status: string): string {
  const map: Record<string, string> = {
    AVAILABLE: 'flow-status-created', IN_USE: 'flow-status-running',
    DIRTY: 'flow-status-pending', IN_CLEANING: 'flow-status-pending',
    HOLD: 'flow-status-hold', SCRAPPED: 'flow-status-cancelled',
  };
  return `flow-status ${map[status] ?? 'flow-status-pending'}`;
}

/** 寿命进度条文案（x / limit；limit 空 = 不限）。 */
function ThresholdBar({ label, value, limit }: { label: string; value: number; limit: number | null }) {
  const hit = limit != null && value >= limit;
  const pct = limit == null || limit <= 0 ? 0 : Math.min(100, Math.round((value / limit) * 100));
  return (
    <div className="filter-bar">
      <span className="dim">{label}</span>
      <span className="mono">{value}{limit == null ? '' : ` / ${limit}`}</span>
      <span className="dim">{limit == null ? '' : `${pct}%`}</span>
      {hit && <span className="flow-status flow-status-cancelled">HOLD</span>}
    </div>
  );
}

export default function CarrierPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const modeRef = useRef<DetailMode>('view');
  const [actionBusy, setActionBusy] = useState(false);
  const [events, setEvents] = useState<CarrierEventView[]>([]);
  const [batchForm, setBatchForm] = useState<BatchFormState>({ specCode: '', quantity: '', prefix: '' });
  const batchJsonRef = useRef(EMPTY_BATCH);
  const [bindForm, setBindForm] = useState<BindFormState>({ lotNo: '' });
  const bindJsonRef = useRef(EMPTY_BIND);
  // 详情头小输入：hold/scrap 原因
  const [reason, setReason] = useState('');

  const specsRes = useResource(({ signal }) => api.listCarrierSpecs({ state: 'ACTIVE' }, { signal: signal ?? undefined }));
  const lotsRes = useResource(({ signal }) => api.listLots(undefined, { signal: signal ?? undefined }));
  const bindableLots = useMemo(
    () => (lotsRes.data ?? []).filter((l) => l.status !== 'CANCELLED' && !l.carrierId),
    [lotsRes.data],
  );

  const md = useMasterDetail<CarrierView>({
    fetchList: (signal) => api.listCarriers(undefined, { signal: signal ?? undefined }),
    remove: async () => {}, // 载具无物理删除：报废是终态动作
    filter: (r, kw) =>
      r.carrierNo.toLowerCase().includes(kw) ||
      (r.currentLotNo ?? '').toLowerCase().includes(kw),
  });
  modeRef.current = md.mode;

  const loadEvents = (carrierNo: string) => {
    api.listCarrierEvents(carrierNo)
      .then((rows) => setEvents(rows))
      .catch(() => setEvents([]));
  };

  useEffect(() => {
    if (md.mode === 'view') {
      setEvents([]);
      setReason('');
      if (md.selected) loadEvents(md.selected.carrierNo);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [md.mode, md.selected]);

  const openCreate = () => {
    setBatchForm({ specCode: '', quantity: '', prefix: '' });
    batchJsonRef.current = EMPTY_BATCH;
    md.enterCreate();
  };

  const specByCode = useMemo(() => {
    const map = new Map<string, CarrierSpecView>();
    (specsRes.data ?? []).forEach((s) => map.set(s.specCode, s));
    return map;
  }, [specsRes.data]);

  const selectedSpec = md.selected ? specByCode.get(md.selected.specCode) ?? null : null;

  const saveBatch = async () => {
    const qty = Number(batchForm.quantity);
    if (!batchForm.specCode || !Number.isInteger(qty) || qty <= 0) {
      toast.error(t('mes.biz.carrier.batchInvalid'));
      return;
    }
    md.setBusy(true);
    try {
      await api.batchCreateCarriers({
        specCode: batchForm.specCode,
        quantity: qty,
        prefix: batchForm.prefix.trim() || undefined,
      });
      toast.success(t('carrier.created'));
      md.backToView();
      md.res.refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const act = async (fn: () => Promise<unknown>, okKey: string, after?: () => void) => {
    setActionBusy(true);
    try {
      await fn();
      toast.success(t(okKey));
      md.res.refresh();
      lotsRes.refresh();
      if (md.selected) loadEvents(md.selected.carrierNo);
      after?.();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      setActionBusy(false);
    }
  };

  const saveBind = async () => {
    if (!md.selected || !bindForm.lotNo) {
      toast.error(t('carrier.form.bindLot'));
      return;
    }
    await act(
      async () => {
        const ret = await api.bindCarrier(md.selected!.carrierNo, bindForm.lotNo.trim());
        // 阈值命中：后端已置脏+告警（200 语义），前端按拒绝提示
        if (ret.rejectedReason) {
          toast.error(t('carrier.thresholdRejected', { reason: ret.rejectedReason }));
        }
      },
      'carrier.bound',
      () => {
        setBindForm({ lotNo: '' });
        bindJsonRef.current = EMPTY_BIND;
      },
    );
  };

  const doScrap = async () => {
    if (!md.selected) return;
    if (!reason.trim()) {
      toast.error(t('mes.biz.carrier.scrapReasonRequired'));
      return;
    }
    await act(() => api.scrapCarrier(md.selected!.carrierNo, reason.trim()), 'carrier.scrapped', () => setReason(''));
  };

  const doHold = async () => {
    if (!md.selected) return;
    await act(() => api.holdCarrier(md.selected!.carrierNo, reason.trim() || undefined), 'carrier.held', () => setReason(''));
  };

  const columns = useMemo<Array<DataTableColumn<CarrierView>>>(
    () => [
      { key: 'carrierNo', titleKey: 'carrier.col.no', width: 190, mono: true },
      { key: 'specCode', titleKey: 'carrier.col.spec', width: 110, mono: true },
      { key: 'carrierType', titleKey: 'carrier.col.type', width: 110, render: (r) => r.carrierType ?? '—' },
      { key: 'waferSize', titleKey: 'carrier.col.size', width: 70, render: (r) => (r.waferSize ? `${r.waferSize}"` : '—') },
      { key: 'capacity', titleKey: 'carrier.col.capacity', width: 70, align: 'right', render: (r) => r.capacity ?? '—' },
      {
        key: 'status', titleKey: 'carrier.col.status', width: 100,
        render: (r) => <span className={statusClass(r.status)}>{t(`carrier.status.${r.status}`)}</span>,
      },
      { key: 'cleanCount', titleKey: 'carrier.col.cleanCount', width: 95, align: 'right' },
      { key: 'useCount', titleKey: 'carrier.col.useCount', width: 110, align: 'right' },
      { key: 'usageMinutes', titleKey: 'carrier.col.usage', width: 125, align: 'right' },
      { key: 'currentLotNo', titleKey: 'carrier.col.lot', width: 150, mono: true, render: (r) => r.currentLotNo ?? '—' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [t],
  );

  const batchFields = useMemo<Array<FormField<BatchFormState>>>(
    () => [
      {
        kind: 'select', key: 'specCode', labelKey: 'carrier.form.spec', required: true,
        options: (specsRes.data ?? []).map((s) => ({ value: s.specCode, label: `${s.specCode} · ${s.specName ?? ''}` })),
      },
      { kind: 'number', key: 'quantity', labelKey: 'carrier.form.quantity', min: 1, step: 1, required: true },
      { kind: 'text', key: 'prefix', labelKey: 'carrier.form.prefix', mono: true,
        hint: t('carrier.form.prefixHint') },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [specsRes.data, t],
  );

  const bindFields = useMemo<Array<FormField<BindFormState>>>(
    () => [
      {
        kind: 'select', key: 'lotNo', labelKey: 'carrier.form.bindLot', required: true,
        options: bindableLots.map((l) => ({
          value: l.lotNo,
          label: `${l.lotNo} · ${l.qty} ${l.uom}`,
        })),
      },
    ],
    [bindableLots],
  );

  const s = md.selected;
  const headerActions = md.mode === 'view' && s ? (
    <>
      {s.status === 'AVAILABLE' && (
        <Can perm={MES_PERMS.carrier.manage}>
          <CimButton type="primary" size="small" disabled={actionBusy}
            onClick={() => { setBindForm({ lotNo: '' }); bindJsonRef.current = EMPTY_BIND; md.enterCreate(); }}>
            {t('carrier.action.bind')}
          </CimButton>
        </Can>
      )}
      {s.status === 'IN_USE' && (
        <Can perm={MES_PERMS.carrier.manage}>
          <CimButton type="primary" size="small" disabled={actionBusy}
            onClick={() => void act(() => api.unbindCarrier(s.carrierNo), 'carrier.unbound')}>
            {t('carrier.action.unbind')}
          </CimButton>
        </Can>
      )}
      {s.status === 'DIRTY' && (
        <Can perm={MES_PERMS.carrier.manage}>
          <CimButton type="primary" size="small" disabled={actionBusy}
            onClick={() => void act(() => api.cleanStartCarrier(s.carrierNo), 'carrier.cleanStarted')}>
            {t('carrier.action.cleanStart')}
          </CimButton>
        </Can>
      )}
      {s.status === 'IN_CLEANING' && (
        <Can perm={MES_PERMS.carrier.manage}>
          <CimButton type="primary" size="small" disabled={actionBusy}
            onClick={() => void act(() => api.cleanDoneCarrier(s.carrierNo), 'carrier.cleanDone')}>
            {t('carrier.action.cleanDone')}
          </CimButton>
        </Can>
      )}
      {(s.status === 'AVAILABLE' || s.status === 'DIRTY') && (
        <Can perm={MES_PERMS.carrier.manage}>
          <CimButton size="small" disabled={actionBusy} onClick={() => void doHold()}>
            {t('carrier.action.hold')}
          </CimButton>
        </Can>
      )}
      {s.status === 'HOLD' && (
        <Can perm={MES_PERMS.carrier.manage}>
          <CimButton type="primary" size="small" disabled={actionBusy}
            onClick={() => void act(() => api.releaseCarrier(s.carrierNo), 'carrier.released')}>
            {t('carrier.action.release')}
          </CimButton>
        </Can>
      )}
      {s.status !== 'SCRAPPED' && s.status !== 'IN_USE' && (
        <Can perm={MES_PERMS.carrier.manage}>
          <CimButton size="small" danger disabled={actionBusy} onClick={() => void doScrap()}>
            {t('carrier.action.scrap')}
          </CimButton>
        </Can>
      )}
    </>
  ) : null;

  const detailIsCreate = md.mode === 'create';
  // create 模式复用为两种弹层：选中实例 → 绑定表单；无选中 → 批量创建表单
  const bindMode = detailIsCreate && !!s;

  return (
    <Page>
      <div className="op-layout">
        <DataTable<CarrierView>
          titleKey="carrier.title"
          subKey="carrier.desc"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'carrier.search' }}
          headActions={
            <Can perm={MES_PERMS.carrier.manage}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('carrier.action.batchCreate')}
              </CimButton>
            </Can>
          }
          onRefresh={() => { md.res.refresh(); specsRes.refresh(); }}
          onRowClick={(r) => void md.onRowClick(r)}
          rowClassName={(r) => (r.id === md.selectedId ? 'row-selected' : '')}
          emptyTitleKey="common.empty"
        />

        <Panel className="op-detail">
          {md.mode === 'view' && !s ? (
            <EmptyState titleKey="mes.common.selectHint" />
          ) : detailIsCreate && !bindMode ? (
            <div className="op-detail-body">
              <div className="op-detail-head">
                <h3 className="op-detail-title">{t('carrier.createTitle')}</h3>
                <div className="op-detail-actions">
                  <CimButton type="primary" size="small" disabled={md.busy} onClick={() => void saveBatch()}>
                    {t('mes.common.save')}
                  </CimButton>
                  <CimButton size="small" onClick={md.backToView}>{t('mes.common.cancel')}</CimButton>
                </div>
              </div>
              <FormGrid
                fields={batchFields}
                value={batchForm}
                onChange={(patch: Record<string, unknown>) =>
                  setBatchForm((f) => ({ ...f, ...(patch as Partial<BatchFormState>) }))
                }
                columns={2}
              />
            </div>
          ) : detailIsCreate && bindMode ? (
            <div className="op-detail-body">
              <div className="op-detail-head">
                <h3 className="op-detail-title">{t('carrier.action.bind')}</h3>
                <span className={statusClass(s!.status)}>{t(`carrier.status.${s!.status}`)}</span>
                <div className="op-detail-actions">
                  <CimButton type="primary" size="small" disabled={actionBusy} onClick={() => void saveBind()}>
                    {t('carrier.action.confirmBind')}
                  </CimButton>
                  <CimButton size="small" onClick={md.backToView}>{t('mes.common.cancel')}</CimButton>
                </div>
              </div>
              <FormGrid
                fields={bindFields}
                value={bindForm}
                onChange={(patch: Record<string, unknown>) =>
                  setBindForm((f) => ({ ...f, ...(patch as Partial<BindFormState>) }))
                }
                columns={2}
              />
            </div>
          ) : (
            <div className="op-detail-body">
              <div className="op-detail-head">
                <h3 className="op-detail-title">{s!.carrierNo}</h3>
                <span className={statusClass(s!.status)}>{t(`carrier.status.${s!.status}`)}</span>
                <span className="dim">{s!.specCode}</span>
                <div className="op-detail-actions">{headerActions}</div>
              </div>

              {(s!.status === 'AVAILABLE' || s!.status === 'DIRTY' || s!.status === 'SCRAPPED') && (
                <div className="pf-bind-section">
                  <FormGrid
                    fields={[{ kind: 'text', key: 'reason', labelKey: 'carrier.form.reason' } as FormField<{ reason: string }>]}
                    value={{ reason }}
                    onChange={(patch: Record<string, unknown>) => setReason(String(patch.reason ?? ''))}
                    columns={1}
                  />
                </div>
              )}

              <div className="pf-bind-section">
                <h4 className="ov-section">{t('carrier.section.info')}</h4>
                <div className="filter-bar">
                  <span className="dim">{t('carrierSpec.col.name')}</span>
                  <span>{selectedSpec?.specName ?? s!.specName ?? '—'}</span>
                  <span className="dim">{t('carrierSpec.col.cleanLimit')}</span>
                  <span className="mono">{selectedSpec?.cleanLimit ?? s!.capacity != null ? '' : ''}</span>
                </div>
                <div className="filter-bar">
                  <span className="dim">{t('carrierSpec.col.useLimit')}</span>
                  <span className="mono">{selectedSpec?.useCountLimit ?? '—'}</span>
                  <span className="dim">{t('carrierSpec.col.timeLimit')}</span>
                  <span className="mono">{selectedSpec?.usageTimeLimitMinutes ?? '—'}</span>
                  <span className="dim">{t('carrierSpec.col.state')}</span>
                  <span>{selectedSpec?.state ?? '—'}</span>
                </div>
              </div>

              <div className="pf-bind-section">
                <h4 className="ov-section">{t('carrier.section.threshold')}</h4>
                <ThresholdBar label={t('carrier.threshold.clean')} value={s!.cleanCount} limit={selectedSpec?.cleanLimit ?? null} />
                <ThresholdBar label={t('carrier.threshold.use')} value={s!.useCount} limit={selectedSpec?.useCountLimit ?? null} />
                <ThresholdBar label={t('carrier.threshold.time')} value={s!.usageMinutes} limit={selectedSpec?.usageTimeLimitMinutes ?? null} />
                <div className="filter-bar">
                  <span className="dim">{t('carrier.holdReason')}</span>
                  <span>{s!.holdReason ?? '—'}</span>
                  <span className="dim">{t('carrier.scrappedReason')}</span>
                  <span>{s!.scrappedReason ?? '—'}</span>
                </div>
                <div className="filter-bar">
                  <span className="dim">{t('carrier.lastCleanedAt')}</span>
                  <span>{s!.lastCleanedAt?.slice(0, 19) ?? '—'}</span>
                  <span className="dim">{t('carrier.firstUseAt')}</span>
                  <span>{s!.firstUseAt?.slice(0, 19) ?? '—'}</span>
                </div>
              </div>

              <div className="pf-bind-section">
                <h4 className="ov-section">{t('carrier.section.events')}</h4>
                {events.length === 0 ? (
                  <p className="dim">{t('common.empty')}</p>
                ) : (
                  events.map((e) => (
                    <div key={e.id} className="filter-bar">
                      <span className="mono">{t(`carrier.event.${e.eventType}`)}</span>
                      <span className="dim">{e.beforeStatus ?? '—'} → {e.afterStatus ?? '—'}</span>
                      <span className="mono">{e.lotNo ?? ''}</span>
                      <span className="dim">{e.occurredAt?.slice(0, 19) ?? ''}</span>
                      {e.detail && <span className="dim">{e.detail}</span>}
                    </div>
                  ))
                )}
              </div>
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
