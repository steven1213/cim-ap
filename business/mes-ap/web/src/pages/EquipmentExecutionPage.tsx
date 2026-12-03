import { useCallback, useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useResource } from '@cim/data';
import { DataTable, EmptyState, Page, Panel, type DataTableColumn } from '@cim/ui';
import * as api from '@/lib/api';
import type { EquipmentHistView, EquipmentProjectionView } from '@/types';

/**
 * 设备执行页（EquipmentExecutionPage）——MDS 设备经 {@code mds.equipment.changed}
 * 单向投影的<b>执行视图</b>（V9，设备执行域设计 §4.1）。
 *
 * <p>主从动线（op-layout，与执行工作台/载具页同构）：左 = 设备列表（当前执行态
 * 徽标，E10 状态着色）；右 = 选中设备的状态履历时间线（from→to/原因/source/时间）。
 * 设备状态真相源在 MES 执行域：TrackIn/Out 随事务自动切换（TRACK_IN/TRACK_OUT），
 * MDS 人工改状态以 PROJECTION source 覆盖——本页不提供任何写操作。</p>
 */

function e10Class(stateCode: string): string {
  const map: Record<string, string> = {
    PRD: 'flow-status flow-status-running',
    SBY: 'flow-status flow-status-active',
    ENG: 'flow-status flow-status-pending',
    SDT: 'flow-status flow-status-frozen',
    UDT: 'flow-status flow-status-cancelled',
    NST: 'flow-status flow-status-disabled',
  };
  return map[stateCode] ?? 'flow-status flow-status-pending';
}

function sourceClass(source: string): string {
  const map: Record<string, string> = {
    INIT: 'flow-status flow-status-created',
    PROJECTION: 'flow-status flow-status-pending',
    TRACK_IN: 'flow-status flow-status-running',
    TRACK_OUT: 'flow-status flow-status-active',
  };
  return map[source] ?? 'flow-status flow-status-pending';
}

export default function EquipmentExecutionPage() {
  const { t } = useTranslation();
  const [selectedCode, setSelectedCode] = useState<string | null>(null);
  const [hist, setHist] = useState<EquipmentHistView[]>([]);
  const res = useResource(({ signal }) => api.listExecutionEquipments({ signal: signal ?? undefined }));

  const loadHist = useCallback(async (code: string) => {
    try {
      setHist(await api.listExecutionEquipmentHist(code));
    } catch {
      setHist([]);
    }
  }, []);

  useEffect(() => {
    if (selectedCode) {
      void loadHist(selectedCode);
    }
  }, [selectedCode, loadHist]);

  // 投影刷新后履历同步重拉（TrackIn/Out 事务会推进状态）
  useEffect(() => {
    if (selectedCode) {
      void loadHist(selectedCode);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [res.data]);

  const columns = useMemo<Array<DataTableColumn<EquipmentProjectionView>>>(
    () => [
      { key: 'equipmentCode', titleKey: 'mes.equipExec.col.code', width: 150, mono: true },
      { key: 'equipmentName', titleKey: 'mes.equipExec.col.name', width: 200, ellipsis: true },
      { key: 'classCode', titleKey: 'mes.equipExec.col.class', width: 120, render: (r) => r.classCode ?? '—' },
      { key: 'waferSizes', titleKey: 'mes.equipExec.col.waferSizes', width: 100,
        render: (r) => (r.waferSizes ? `${r.waferSizes}"` : '—') },
      { key: 'batch', titleKey: 'mes.equipExec.col.batch', width: 90, align: 'right',
        render: (r) => (r.batchMin != null || r.batchMax != null
          ? `${r.batchMin ?? '—'}~${r.batchMax ?? '—'}` : '—') },
      {
        key: 'stateCode', titleKey: 'mes.equipExec.col.state', width: 90,
        render: (r) => <span className={e10Class(r.stateCode)}>{r.stateCode}</span>,
      },
      { key: 'mdsVersion', titleKey: 'mes.equipExec.col.version', width: 90, align: 'right' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [t],
  );

  const histColumns = useMemo<Array<DataTableColumn<EquipmentHistView>>>(
    () => [
      { key: 'occurredAt', titleKey: 'mes.equipExec.col.time', width: 170,
        render: (h) => (h.occurredAt ?? '').replace('T', ' ').slice(0, 19) },
      {
        key: 'transition', titleKey: 'mes.equipExec.col.transition', width: 140,
        render: (h) => (
          <span className="mono">
            {h.fromState} → {h.toState}
          </span>
        ),
      },
      {
        key: 'source', titleKey: 'mes.equipExec.col.source', width: 120,
        render: (h) => <span className={sourceClass(h.source)}>{t(`mes.equipExec.source.${h.source}`)}</span>,
      },
      { key: 'reasonCode', titleKey: 'mes.equipExec.col.reason', width: 130, render: (h) => h.reasonCode ?? '—' },
      { key: 'remark', titleKey: 'mes.equipExec.col.remark', ellipsis: true, render: (h) => h.remark ?? '—' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [t],
  );

  const selected = (res.data ?? []).find((e) => e.equipmentCode === selectedCode) ?? null;

  return (
    <Page>
      <div className="op-layout">
        <DataTable<EquipmentProjectionView>
          titleKey="mes.equipExec.title"
          subKey="mes.equipExec.desc"
          columns={columns}
          rows={res.data ?? []}
          rowKey={(r) => r.equipmentCode}
          loading={res.loading}
          error={res.error?.message ?? null}
          onRetry={res.refresh}
          onRefresh={() => void res.refresh()}
          onRowClick={(r) => setSelectedCode(r.equipmentCode)}
          rowClassName={(r) => (r.equipmentCode === selectedCode ? 'row-selected' : '')}
          emptyTitleKey="common.empty"
        />

        <Panel className="op-detail">
          <div className="op-detail-body">
            {selected ? (
              <>
                <div className="op-detail-head">
                  <h3 className="op-detail-title">
                    <span className={e10Class(selected.stateCode)} style={{ marginRight: 8 }}>
                      {selected.stateCode}
                    </span>
                    {selected.equipmentCode} · {selected.equipmentName}
                  </h3>
                </div>
                <h4 className="exec-card-label" style={{ margin: '8px 0' }}>
                  {t('mes.equipExec.histTitle')}
                </h4>
                {hist.length === 0 ? (
                  <EmptyState titleKey="mes.equipExec.noHist" />
                ) : (
                  <DataTable rows={hist} columns={histColumns} rowKey={(h: EquipmentHistView) => `${h.equipmentCode}-${h.occurredAt ?? ''}`} />
                )}
              </>
            ) : (
              <EmptyState titleKey="mes.equipExec.pickOne" />
            )}
          </div>
        </Panel>
      </div>
    </Page>
  );
}
