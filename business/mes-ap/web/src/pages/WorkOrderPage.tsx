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
import type { WorkOrderView } from '@/types';

/**
 * 工单（WorkOrderPage）——与 MDS 同一套「左列表 + 右详情」动线。
 *
 * <p>人工建单引用 ACTIVE 的 MDS Flow 投影；发工/完工/撤销是对象级状态动作贴详情头。
 * 数量守恒（累计不得超订单总量、完工不得超已发工数）、排程窗口（须落在订单计划起止内）、
 * 撤销回退占用数量均由后端守门，本页只做交互。</p>
 */

interface WorkOrderFormState {
  orderNo: string;
  flowCode: string;
  qtyPlanned: string;
  siteCode: string;
  scheduledStart: string;
  scheduledEnd: string;
}

function formFrom(row: WorkOrderView | null, defaultOrderNo: string): WorkOrderFormState {
  return {
    orderNo: row?.id ?? defaultOrderNo, // create 模式用订单 id；view 态订单号展示在详情头
    flowCode: row?.flowCode ?? '',
    qtyPlanned: row?.qtyPlanned != null ? String(row.qtyPlanned) : '',
    siteCode: row?.siteCode ?? '',
    scheduledStart: row?.scheduledStartAt?.slice(0, 16) ?? '',
    scheduledEnd: row?.scheduledEndAt?.slice(0, 16) ?? '',
  };
}

function statusClass(status: string): string {
  const map: Record<string, string> = {
    CREATED: 'flow-status-created', SCHEDULED: 'flow-status-pending', RELEASED: 'flow-status-released',
    RUNNING: 'flow-status-running', COMPLETED: 'flow-status-completed',
    CANCELLED: 'flow-status-cancelled', HOLD: 'flow-status-frozen',
  };
  return `flow-status ${map[status] ?? 'flow-status-pending'}`;
}

export default function WorkOrderPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const [form, setForm] = useState<WorkOrderFormState>(() => formFrom(null, ''));
  const initialJsonRef = useRef(JSON.stringify(formFrom(null, '')));
  const modeRef = useRef<DetailMode>('view');
  const [actionBusy, setActionBusy] = useState(false);
  const [doneQty, setDoneQty] = useState('');
  const [scrapQty, setScrapQty] = useState('');

  // 建单表单的生产订单下拉数据源（后端只暴露列表，前端按 CONFIRMED/IN_PROGRESS 过滤）。
  const ordersRes = useResource(({ signal }) => api.listProductOrders({ signal }));
  const creatableOrders = useMemo(
    () => (ordersRes.data ?? []).filter((o) => o.status === 'CONFIRMED' || o.status === 'IN_PROGRESS'),
    [ordersRes.data],
  );

  const md = useMasterDetail<WorkOrderView>({
    fetchList: (signal) => api.listWorkOrders(undefined, { signal: signal ?? undefined }),
    remove: async () => {}, // 工单无删除动作：取消由订单级状态机处理，不提供批量删除入口
    filter: (r, kw) =>
      r.workOrderNo.toLowerCase().includes(kw) ||
      r.flowCode.toLowerCase().includes(kw),
    isDirty: () => modeRef.current !== 'view' && JSON.stringify(form) !== initialJsonRef.current,
  });
  modeRef.current = md.mode;

  useEffect(() => {
    if (md.mode === 'view') {
      setForm(formFrom(md.selected, ''));
      setDoneQty('');
      setScrapQty('');
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [md.mode, md.selected]);

  const openCreate = () => {
    setForm(formFrom(null, creatableOrders[0]?.orderNo ?? ''));
    initialJsonRef.current = JSON.stringify(formFrom(null, creatableOrders[0]?.orderNo ?? ''));
    md.enterCreate();
  };

  const save = async () => {
    if (!form.orderNo || !form.flowCode.trim() || !form.qtyPlanned || Number(form.qtyPlanned) <= 0) {
      toast.error(t('wo.form.invalid'));
      return;
    }
    // 成对填写 + 先始后终；与订单计划窗口的交叉校验由后端守门（权威）
    if (Boolean(form.scheduledStart) !== Boolean(form.scheduledEnd)
        || (form.scheduledStart && form.scheduledStart >= form.scheduledEnd)) {
      toast.error(t('wo.form.windowInvalid'));
      return;
    }
    md.setBusy(true);
    try {
      const ret = await api.createWorkOrder({
        orderNo: form.orderNo,
        flowCode: form.flowCode.trim(),
        qtyPlanned: Number(form.qtyPlanned),
        siteCode: form.siteCode.trim() || undefined,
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
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      setActionBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<WorkOrderView>>>(
    () => [
      { key: 'workOrderNo', titleKey: 'wo.col.no', width: 170, mono: true },
      { key: 'flowCode', titleKey: 'wo.col.flow', width: 140, mono: true },
      { key: 'qtyPlanned', titleKey: 'wo.col.planned', width: 105, align: 'right' },
      { key: 'qtyReleased', titleKey: 'wo.col.released', width: 105, align: 'right' },
      { key: 'qtyCompleted', titleKey: 'wo.col.completed', width: 105, align: 'right' },
      {
        key: 'status', titleKey: 'wo.col.status', width: 110,
        render: (r) => <span className={statusClass(r.status)}>{r.status}</span>,
      },
    ],
    [t],
  );

  const fields = useMemo<Array<FormField<WorkOrderFormState>>>(
    () => [
      {
        kind: 'select', key: 'orderNo', labelKey: 'wo.form.orderNo', required: md.mode === 'create',
        disabled: md.mode !== 'create',
        options: creatableOrders.map((o) => ({ value: o.orderNo, label: `${o.orderNo} · ${o.productCode}` })),
      },
      { kind: 'text', key: 'flowCode', labelKey: 'wo.form.flow', mono: true,
        required: md.mode === 'create', disabled: md.mode !== 'create' },
      { kind: 'number', key: 'qtyPlanned', labelKey: 'wo.form.qty', min: 0.0001, step: 1,
        required: md.mode === 'create', disabled: md.mode !== 'create' },
      { kind: 'datetime', key: 'scheduledStart', labelKey: 'wo.form.scheduledStart', disabled: md.mode !== 'create' },
      { kind: 'datetime', key: 'scheduledEnd', labelKey: 'wo.form.scheduledEnd', disabled: md.mode !== 'create' },
      { kind: 'text', key: 'siteCode', labelKey: 'wo.form.site', disabled: md.mode !== 'create' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, creatableOrders, t],
  );

  const selectedOrderNo = useMemo(() => {
    if (!md.selected) return null;
    return creatableOrders.find((o) => o.id === md.selected!.productOrderId)?.orderNo
      ?? (ordersRes.data ?? []).find((o) => o.id === md.selected!.productOrderId)?.orderNo
      ?? md.selected.productOrderId;
  }, [md.selected, creatableOrders, ordersRes.data]);

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MES_PERMS.workOrder.release}>
        <CimButton type="primary" size="small" disabled={!['CREATED', 'SCHEDULED'].includes(md.selected.status) || actionBusy}
          onClick={() => void act(() => api.releaseWorkOrder(md.selected!.workOrderNo), 'wo.action.released')}>
          {t('wo.action.release')}
        </CimButton>
      </Can>
      <Can perm={MES_PERMS.workOrder.complete}>
        <CimButton size="small" disabled={!['RELEASED', 'RUNNING'].includes(md.selected.status) || actionBusy}
          onClick={() => void act(
            () => api.completeWorkOrder(md.selected!.workOrderNo,
              doneQty === '' ? 0 : Number(doneQty), scrapQty === '' ? 0 : Number(scrapQty)),
            'wo.action.completed')}>
          {t('wo.action.complete')}
        </CimButton>
      </Can>
      <Can perm={MES_PERMS.workOrder.cancel}>
        <CimButton size="small" danger
          disabled={['COMPLETED', 'CANCELLED'].includes(md.selected.status) || actionBusy}
          onClick={() => void act(() => api.cancelWorkOrder(md.selected!.workOrderNo), 'wo.action.cancelled')}>
          {t('wo.action.cancel')}
        </CimButton>
      </Can>
    </>
  ) : null;

  return (
    <Page>
      <div className="op-layout">
        <DataTable<WorkOrderView>
          titleKey="wo.title"
          subKey="wo.desc"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'wo.search' }}
          actions={
            <Can perm={MES_PERMS.workOrder.create}>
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
                  <h3 className="op-detail-title">{t('wo.createTitle')}</h3>
                ) : (
                  <>
                    <h3 className="op-detail-title">{md.selected!.workOrderNo}</h3>
                    <span className={statusClass(md.selected!.status)}>{md.selected!.status}</span>
                    {selectedOrderNo && <span className="dim">{selectedOrderNo}</span>}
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
                  setForm((f) => ({ ...f, ...(patch as Partial<WorkOrderFormState>) }))
                }
                columns={2}
              />

              {md.mode === 'view' && md.selected && ['RELEASED', 'RUNNING'].includes(md.selected.status) && (
                <div className="pf-bind-section">
                  <h4 className="ov-section">{t('wo.section.complete')}</h4>
                  <div className="filter-bar">
                    <input aria-label={t('wo.action.done')} placeholder={t('wo.action.done')} type="number" min="0" step="any"
                      value={doneQty} onChange={(e) => setDoneQty(e.target.value)} />
                    <input aria-label={t('wo.action.scrap')} placeholder={t('wo.action.scrap')} type="number" min="0" step="any"
                      value={scrapQty} onChange={(e) => setScrapQty(e.target.value)} />
                    <span className="dim">{t('wo.completeHint', { released: md.selected.qtyReleased })}</span>
                  </div>
                </div>
              )}
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
