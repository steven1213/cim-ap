import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useResource } from '@cim/data';
import {
  Can,
  CimButton,
  DataTable,
  EmptyState,
  FormGrid,
  Panel,
  useToast,
  type DataTableColumn,
} from '@cim/ui';
import * as api from '@/lib/api';
import { MES_PERMS } from '@/lib/permCodes';
import type {
  ExecutionContextView,
  ExecutionHistView,
  ExecutionLotView,
  FlowGraphView,
  LotView,
} from '@/types';

/**
 * 批次执行工作台（ExecutionPage）——路线执行引擎前端（V8，路线执行设计 §7）。
 *
 * <p>主从动线（op-layout，与载具页同构）：左 = 可执行批次列表（RELEASED/HOLD）；
 * 右 = 执行面板——当前步信息卡 + 下一站预览（PFI）+ 四段事务按钮组（按 step_state
 * 显隐，后端校验链权威守门）+ 报工表单 + Hold/Release（Release 独立权限）+
 * Flow 进度条 + Move 事务履历时间线（五要素）。</p>
 */

interface TrackInFormState {
  eqpId: string;
  chamberId: string;
  recipeId: string;
  paramJson: string;
}

interface TrackOutFormState {
  qtyGood: string;
  qtyScrap: string;
  scrapReason: string;
  paramJson: string;
}

function eventTypeClass(t: string): string {
  const map: Record<string, string> = {
    MOVE_IN: 'flow-status-pending', TRACK_IN: 'flow-status-running',
    TRACK_OUT: 'flow-status-running', MOVE_OUT: 'flow-status-created',
    COMPLETE: 'flow-status-created', HOLD: 'flow-status-hold',
    RELEASE: 'flow-status-created', AUTO_HOLD: 'flow-status-hold',
  };
  return `flow-status ${map[t] ?? 'flow-status-pending'}`;
}

export default function ExecutionPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const lotsRes = useResource(({ signal }) =>
    api.listLots(undefined, { signal: signal ?? undefined }));

  const [selectedLotNo, setSelectedLotNo] = useState<string | null>(null);
  const [ctx, setCtx] = useState<ExecutionContextView | null>(null);
  const [graph, setGraph] = useState<FlowGraphView | null>(null);
  const [hist, setHist] = useState<ExecutionHistView[]>([]);
  const [trackInForm, setTrackInForm] = useState<TrackInFormState>(
    { eqpId: '', chamberId: '', recipeId: '', paramJson: '' });
  const [trackOutForm, setTrackOutForm] = useState<TrackOutFormState>(
    { qtyGood: '', qtyScrap: '', scrapReason: '', paramJson: '' });
  const [holdReason, setHoldReason] = useState('');
  const [busy, setBusy] = useState(false);

  const refreshDetail = useCallback(async (lotNo: string) => {
    try {
      const c = await api.getExecutionContext(lotNo);
      setCtx(c);
      setHist(await api.listExecutionHist(lotNo));
      if (c.lot.flowCode && c.lot.flowVersion != null) {
        setGraph(await api.getFlowGraph(c.lot.flowCode, c.lot.flowVersion));
      } else {
        setGraph(null);
      }
    } catch {
      setCtx(null);
      setGraph(null);
      setHist([]);
    }
  }, []);

  useEffect(() => {
    if (selectedLotNo) {
      void refreshDetail(selectedLotNo);
    }
  }, [selectedLotNo, refreshDetail]);

  // 切换批次即清空表单（D8）：上机/报工表单带着上一批的设备与数量极易误报工
  useEffect(() => {
    setTrackInForm({ eqpId: '', chamberId: '', recipeId: '', paramJson: '' });
    setTrackOutForm({ qtyGood: '', qtyScrap: '', scrapReason: '', paramJson: '' });
    setHoldReason('');
  }, [selectedLotNo]);

  const executableLots = (lotsRes.data ?? []).filter(
    (l: LotView) => l.lotClass !== 'NPW' && (l.status === 'RELEASED' || l.status === 'HOLD'));

  // 设备投影（TrackIn 下拉数据源；SBY 且 ACTIVE 可选，其余置灰——后端硬门兜底）
  const eqpRes = useResource(({ signal }) => api.listExecutionEquipments({ signal }));
  const eqpOptions = (eqpRes.data ?? []).map((e) => ({
    value: e.equipmentCode,
    label: `${e.equipmentCode} · ${e.equipmentName}`,
    hint: e.stateCode,
    disabled: e.stateCode !== 'SBY' || e.state === 'DISABLED',
  }));

  const run = async (fn: () => Promise<unknown>, okMsg?: string) => {
    if (!selectedLotNo) return;
    setBusy(true);
    try {
      await fn();
      if (okMsg) toast.success(okMsg);
      await refreshDetail(selectedLotNo);
      await lotsRes.refresh();
      await eqpRes.refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  };

  const lot: ExecutionLotView | null = ctx?.lot ?? null;
  const isReleased = lot?.status === 'RELEASED';
  const isIdle = lot?.stepState === 'IDLE';
  const isTrackedIn = lot?.stepState === 'TRACKED_IN';

  const showMoveIn = isReleased && isIdle;
  const showTrackIn = isReleased && isIdle;
  const showTrackOut = isReleased && isTrackedIn;
  const showMoveOut = isReleased && isIdle && !ctx?.atEnd;
  const showComplete = isReleased && isIdle && !!ctx?.atEnd;

  const lotColumns: Array<DataTableColumn<LotView>> = [
    { key: 'lotNo', titleKey: 'mes.execution.col.lotNo', render: (l) => l.lotNo },
    { key: 'status', titleKey: 'mes.execution.col.status',
      render: (l) => (
        <span className="flow-status flow-status-pending">{l.status}</span>
      ) },
    { key: 'op', titleKey: 'mes.execution.col.currentOp',
      render: (l) => (l as LotView & { currentOperationCode?: string | null }).currentOperationCode ?? '—' },
    { key: 'qty', titleKey: 'mes.execution.col.qty',
      // 数量口径（D9）：完工量只在 complete 收口才有值，在制批次显示「完工量/总量」恒为 0/N
      // 有误导——改为展示批次总量，已发生报废时追加扣减提示
      render: (l) => `${l.qty ?? 0}${(l.qtyScrapped ?? 0) > 0 ? ` (-${l.qtyScrapped})` : ''}` },
  ];

  const histColumns: Array<DataTableColumn<ExecutionHistView>> = [
    { key: 'occurredAt', titleKey: 'mes.execution.col.time',
      render: (h) => (h.occurredAt ?? '').replace('T', ' ').slice(0, 19) },
    { key: 'eventType', titleKey: 'mes.execution.col.event',
      render: (h) => (
        <span className={eventTypeClass(h.eventType)}>
          {t(`mes.execution.event.${h.eventType}`)}
        </span>
      ) },
    { key: 'step', titleKey: 'mes.execution.col.step',
      render: (h) => (h.stepName ?? h.operationCode) ?? '—' },
    { key: 'eqp', titleKey: 'mes.execution.col.equipment', render: (h) => h.eqpId ?? '—' },
    { key: 'qty', titleKey: 'mes.execution.col.qty',
      render: (h) => (h.eventType === 'TRACK_OUT' ? `+${h.qtyGood ?? 0} / -${h.qtyScrap ?? 0}` : '—') },
    { key: 'user', titleKey: 'mes.execution.col.user', render: (h) => h.userId ?? '—' },
  ];

  return (
    <div className="op-layout">
      <DataTable<LotView>
        titleKey="mes.execution.title"
        subKey="mes.execution.subtitle"
        columns={lotColumns}
        rows={executableLots}
        rowKey={(r) => r.lotNo}
        loading={lotsRes.loading}
        error={lotsRes.error?.message ?? null}
        onRetry={lotsRes.refresh}
        onRefresh={() => { lotsRes.refresh(); if (selectedLotNo) void refreshDetail(selectedLotNo); }}
        onRowClick={(r) => setSelectedLotNo(r.lotNo)}
        rowClassName={(r) => (r.lotNo === selectedLotNo ? 'row-selected' : '')}
        emptyTitleKey="mes.execution.noLots"
      />

      <Panel className="op-detail">
        {!ctx || !lot ? (
          <EmptyState titleKey="mes.execution.pickLot" />
        ) : (
          <div className="op-detail-body">
            {/* —— 当前步 / 下一站 / 进度 —— */}
            <div className="exec-cards">
              <div className="exec-card">
                <div className="exec-card-label">{t('mes.execution.currentStep')}</div>
                {ctx.current ? (
                  <>
                    <div className="exec-card-value">
                      {ctx.current.stepName ?? ctx.current.operationCode}
                    </div>
                    <div className="exec-card-meta">
                      {ctx.current.operationCode}
                      {ctx.current.recipeRef ? ` · ${ctx.current.recipeRef}` : ''}
                      {ctx.current.equipType ? ` · ${ctx.current.equipType}` : ''}
                      {ctx.current.holdPoint ? ` · ${t('mes.execution.holdPointTag')}` : ''}
                    </div>
                  </>
                ) : (
                  <div className="exec-card-value">—</div>
                )}
              </div>
              <div className="exec-card">
                <div className="exec-card-label">{t('mes.execution.nextStep')}</div>
                {ctx.next ? (
                  <>
                    <div className="exec-card-value">
                      {ctx.next.stepName ?? ctx.next.operationCode}
                    </div>
                    <div className="exec-card-meta">{ctx.next.operationCode}</div>
                  </>
                ) : (
                  <div className="exec-card-value">
                    {ctx.atEnd ? t('mes.execution.atEnd') : '—'}
                  </div>
                )}
              </div>
              <div className="exec-card">
                <div className="exec-card-label">{t('mes.execution.progress')}</div>
                <div className="exec-card-value">
                  {lot.qtyCompleted ?? 0} / {lot.qty ?? 0}
                  {(lot.qtyScrapped ?? 0) > 0 ? ` (-${lot.qtyScrapped})` : ''}
                </div>
                <div className="exec-card-meta">
                  {t('mes.execution.carrier')}: {lot.carrierId ?? t('mes.execution.noCarrier')}
                </div>
              </div>
            </div>

            {/* —— Flow 进度条（可执行步打点）—— */}
            {graph && graph.steps.length > 0 && (
              <div className="exec-progress">
                {graph.steps
                  .filter((s) => s.stepType === 'PROCESS' || s.stepType === 'INSPECT')
                  .map((s) => (
                    <span
                      key={s.stepId}
                      className={`exec-progress-node ${ctx.current?.stepId === s.stepId ? 'is-current' : ''}`}
                      title={`${s.stepName ?? s.operationCode}${s.holdPoint ? ' ⏸' : ''}`}
                    >
                      {s.operationCode ?? s.stepCode}
                    </span>
                  ))}
              </div>
            )}

            {/* —— 状态横幅 —— */}
            {lot.status === 'HOLD' && (
              <div className="exec-banner exec-banner-warn">
                {t('mes.execution.holdBanner', { reason: lot.holdReason ?? '' })}
              </div>
            )}
            {isTrackedIn && (
              <div className="exec-banner">
                {t('mes.execution.trackedInBanner', {
                  eqp: lot.trackInEqpId ?? '',
                  at: (lot.trackInAt ?? '').replace('T', ' ').slice(0, 19),
                })}
              </div>
            )}

            {/* —— 四段事务按钮组（显隐 = 体验层；权威守门在后端校验链）—— */}
            <div className="exec-actions">
              <Can perm={MES_PERMS.execution.operate}>
                {showMoveIn && (
                  <CimButton type="primary" size="small" disabled={busy}
                    onClick={() => void run(() => api.moveInLot(lot.lotNo), t('mes.execution.movedIn'))}>
                    {t('mes.execution.action.moveIn')}
                  </CimButton>
                )}
                {showTrackIn && (
                  <CimButton type="primary" size="small" disabled={busy}
                    onClick={() => {
                      if (!trackInForm.eqpId.trim()) {
                        toast.error(t('mes.execution.eqpRequired'));
                        return;
                      }
                      void run(() => api.trackInLot(lot.lotNo, {
                        eqpId: trackInForm.eqpId.trim(),
                        chamberId: trackInForm.chamberId.trim() || undefined,
                        recipeId: trackInForm.recipeId.trim() || undefined,
                        paramJson: trackInForm.paramJson.trim() || undefined,
                      }), t('mes.execution.trackedIn'));
                    }}>
                    {t('mes.execution.action.trackIn')}
                  </CimButton>
                )}
                {showTrackOut && (
                  <CimButton type="primary" size="small" disabled={busy}
                    onClick={() => {
                      const good = Number(trackOutForm.qtyGood || 0);
                      const scrap = Number(trackOutForm.qtyScrap || 0);
                      if (good <= 0 && scrap <= 0) {
                        toast.error(t('mes.execution.qtyRequired'));
                        return;
                      }
                      if (scrap > 0 && !trackOutForm.scrapReason.trim()) {
                        toast.error(t('mes.execution.scrapReasonRequired'));
                        return;
                      }
                      // 报废上限预检（D10）：累计报废不得超出批次总量（后端权威守门，这里是即时反馈）
                      const scrapRemain = Number(lot.qty ?? 0) - Number(lot.qtyScrapped ?? 0);
                      if (scrap > scrapRemain) {
                        toast.error(t('mes.execution.scrapExceeded', { remain: scrapRemain }));
                        return;
                      }
                      void run(() => api.trackOutLot(lot.lotNo, {
                        qtyGood: good > 0 ? good : undefined,
                        qtyScrap: scrap > 0 ? scrap : undefined,
                        scrapReason: scrap > 0 ? trackOutForm.scrapReason.trim() : undefined,
                        paramJson: trackOutForm.paramJson.trim() || undefined,
                      }), t('mes.execution.trackedOut'));
                    }}>
                    {t('mes.execution.action.trackOut')}
                  </CimButton>
                )}
                {showMoveOut && (
                  <CimButton size="small" disabled={busy}
                    onClick={() => void run(() => api.moveOutLot(lot.lotNo), t('mes.execution.movedOut'))}>
                    {t('mes.execution.action.moveOut')}
                  </CimButton>
                )}
                {showComplete && (
                  <CimButton size="small" disabled={busy}
                    onClick={() => void run(() => api.completeLot(lot.lotNo), t('mes.execution.completed'))}>
                    {t('mes.execution.action.complete')}
                  </CimButton>
                )}
                {isReleased && (
                  <CimButton size="small" disabled={busy}
                    onClick={() => void run(
                      () => api.holdExecutionLot(lot.lotNo, holdReason.trim() || undefined),
                      t('mes.execution.held'))}>
                    {t('mes.execution.action.hold')}
                  </CimButton>
                )}
              </Can>
              <Can perm={MES_PERMS.execution.release}>
                {lot.status === 'HOLD' && (
                  <CimButton type="primary" size="small" disabled={busy}
                    onClick={() => void run(() => api.releaseExecutionLot(lot.lotNo), t('mes.execution.released'))}>
                    {t('mes.execution.action.release')}
                  </CimButton>
                )}
              </Can>
            </div>

            {/* —— 表单区 —— */}
            {isReleased && isIdle && (
              <FormGrid<TrackInFormState>
                fields={[
                  { key: 'eqpId', labelKey: 'mes.execution.form.eqpId', kind: 'select',
                    required: true, options: eqpOptions, showSearch: true,
                    placeholderKey: 'mes.execution.form.eqpPlaceholder' },
                  { key: 'chamberId', labelKey: 'mes.execution.form.chamberId', kind: 'text' },
                  { key: 'recipeId', labelKey: 'mes.execution.form.recipeId', kind: 'text',
                    placeholder: ctx.current?.recipeRef ?? undefined },
                  { key: 'paramJson', labelKey: 'mes.execution.form.paramJson', kind: 'text' },
                ]}
                value={trackInForm}
                onChange={(patch) => setTrackInForm((f) => ({ ...f, ...patch }))}
                columns={2}
              />
            )}
            {isReleased && isTrackedIn && (
              <FormGrid<TrackOutFormState>
                fields={[
                  { key: 'qtyGood', labelKey: 'mes.execution.form.qtyGood', kind: 'text' },
                  { key: 'qtyScrap', labelKey: 'mes.execution.form.qtyScrap', kind: 'text' },
                  { key: 'scrapReason', labelKey: 'mes.execution.form.scrapReason', kind: 'text' },
                  { key: 'paramJson', labelKey: 'mes.execution.form.paramJson', kind: 'text' },
                ]}
                value={trackOutForm}
                onChange={(patch) => setTrackOutForm((f) => ({ ...f, ...patch }))}
                columns={2}
              />
            )}
            {isReleased && (
              <FormGrid<{ holdReason: string }>
                fields={[{ key: 'holdReason', labelKey: 'mes.execution.form.holdReason', kind: 'text' }]}
                value={{ holdReason }}
                onChange={(patch) => setHoldReason(patch.holdReason ?? '')}
              />
            )}

            {/* —— 履历时间线 —— */}
            <h4 className="exec-card-label" style={{ marginTop: 10 }}>
              {t('mes.execution.histTitle')}
            </h4>
            {hist.length === 0 ? (
              <EmptyState titleKey="mes.execution.noHist" />
            ) : (
              <DataTable rows={hist} columns={histColumns}
                rowKey={(h) => `${h.occurredAt}-${h.eventType}-${h.stepNo ?? ''}-${h.operationCode ?? ''}-${h.eqpId ?? ''}-${h.qtyGood ?? ''}-${h.qtyScrap ?? ''}-${h.userId ?? ''}`} />
            )}
          </div>
        )}
      </Panel>
    </div>
  );
}
