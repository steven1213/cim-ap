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
import type { ProductOrderView } from '@/types';

/**
 * 生产订单（ProductOrderPage）——与 MDS 各管理页同一套「左列表 + 右详情」动线。
 *
 * <p>高频动线（搜索 → 点选 → 查看详情）零弹窗；新建走右侧详情 create 模式；
 * 对象级动作（确认/取消）贴详情头。ERP 来源只读（由防腐层事件落库，不在本地编辑）。
 * 本地创建与 ERP 下发共用后端领域服务，本页只是本地入口。Site 属于工单执行层，不在本页维护。</p>
 */

interface OrderFormState {
  orderName: string;
  productCode: string;
  productVersion: string;
  productDescription: string;
  qtyOrdered: string;
  uom: string;
  priority: string;
  dueAt: string;
  plannedStartAt: string;
  plannedEndAt: string;
}

function formFrom(row: ProductOrderView | null): OrderFormState {
  return {
    orderName: row?.orderName ?? '',
    productCode: row?.productCode ?? '',
    productVersion: row?.productVersion ?? '',
    productDescription: row?.productDescription ?? '',
    qtyOrdered: row?.qtyOrdered != null ? String(row.qtyOrdered) : '',
    uom: row?.uom ?? 'EA',
    priority: row?.priority != null ? String(row.priority) : '',
    dueAt: row?.dueAt ?? '',
    plannedStartAt: row?.plannedStartAt ?? '',
    plannedEndAt: row?.plannedEndAt ?? '',
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

/** 状态语义色（与 MDS flow-status 同款 CSS 类）。 */
function statusClass(status: string): string {
  const map: Record<string, string> = {
    DRAFT: 'flow-status-draft', RECEIVED: 'flow-status-pending', CONFIRMED: 'flow-status-confirmed',
    IN_PROGRESS: 'flow-status-running', COMPLETED: 'flow-status-completed',
    CANCELLED: 'flow-status-cancelled', CLOSED: 'flow-status-disabled', HOLD: 'flow-status-frozen',
  };
  return `flow-status ${map[status] ?? 'flow-status-pending'}`;
}

export default function ProductOrderPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const [form, setForm] = useState<OrderFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');
  const [actionBusy, setActionBusy] = useState(false);

  // 建单可选产品（MDS 启用产品投影）；与 MDS 页的 techOptions 同款数据源范式。
  const productsRes = useResource(({ signal }) => api.listAvailableProducts({ signal }));
  // 工序列表供详情展示「已拆工单」跳转依据；工单页按 orderNo 过滤查询。
  const workOrdersRes = useResource(({ signal }) => api.listWorkOrders(undefined, { signal }));

  const md = useMasterDetail<ProductOrderView>({
    fetchList: (signal) => api.listProductOrders({ signal: signal ?? undefined }),
    remove: (id) => api.cancelProductOrder(id).then(() => undefined), // 取消走领域状态机，非物理删除
    filter: (r, kw) =>
      r.orderNo.toLowerCase().includes(kw) ||
      (r.orderName ?? '').toLowerCase().includes(kw) ||
      r.productCode.toLowerCase().includes(kw) ||
      (r.externalOrderNo ?? '').toLowerCase().includes(kw),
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

  // 本地 DRAFT 可编辑（ERP 来源 / 非 DRAFT 由按钮显示门 + 后端双重拒绝）。
  const openEdit = async (row: ProductOrderView) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.productCode.trim() || !form.qtyOrdered || Number(form.qtyOrdered) <= 0) {
      toast.error(t('po.form.invalid'));
      return;
    }
    md.setBusy(true);
    try {
      const input: api.CreateProductOrderInput = {
        orderName: form.orderName.trim() || undefined,
        productCode: form.productCode.trim(),
        productVersion: form.productVersion.trim() || undefined,
        productDescription: form.productDescription.trim() || undefined,
        qtyOrdered: Number(form.qtyOrdered),
        uom: form.uom.trim() || 'EA',
        priority: form.priority === '' ? undefined : Number(form.priority),
        dueAt: form.dueAt || undefined,
        plannedStartAt: form.plannedStartAt || undefined,
        plannedEndAt: form.plannedEndAt || undefined,
      };
      const ret = md.mode === 'edit'
        ? await api.updateProductOrder(md.selected!.orderNo, input)
        : await api.createProductOrder(input);
      toast.success(md.mode === 'edit' ? t('mes.common.saved') : t('mes.common.created'));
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

  const columns = useMemo<Array<DataTableColumn<ProductOrderView>>>(
    () => [
      { key: 'orderNo', titleKey: 'po.col.orderNo', width: 170, mono: true },
      { key: 'orderName', titleKey: 'po.col.orderName', width: 150,
        render: (r) => r.orderName ?? '—' },
      {
        key: 'source', titleKey: 'po.col.source', width: 88,
        render: (r) => <span className={r.source === 'ERP' ? 'dim-badge' : ''}>{r.source}</span>,
      },
      { key: 'externalOrderNo', titleKey: 'po.col.externalNo', width: 140, render: (r) => r.externalOrderNo ?? '—' },
      { key: 'productCode', titleKey: 'po.col.product', width: 140, mono: true },
      { key: 'qtyOrdered', titleKey: 'po.col.qty', width: 105, align: 'right' },
      {
        key: 'status', titleKey: 'po.col.status', width: 110,
        render: (r) => <span className={statusClass(r.status)}>{r.status}</span>,
      },
      { key: 'qtyAssigned', titleKey: 'po.col.assigned', width: 105, align: 'right' },
    ],
    [t],
  );

  const productOptions = useMemo(
    () => (productsRes.data ?? []).map((p) => ({ value: p.productCode, label: `${p.productCode} · ${p.productName}` })),
    [productsRes.data],
  );

  const editable = md.mode === 'create' || md.mode === 'edit';

  const fields = useMemo<Array<FormField<OrderFormState>>>(
    () => [
      { kind: 'text', key: 'orderName', labelKey: 'po.form.orderName', disabled: !editable },
      {
        kind: 'select', key: 'productCode', labelKey: 'po.form.product',
        options: productOptions, showSearch: true, allowClear: true,
        placeholderKey: 'po.form.productPlaceholder',
        required: md.mode === 'create', disabled: !editable,
      },
      { kind: 'text', key: 'productVersion', labelKey: 'po.form.productVersion', disabled: !editable },
      { kind: 'textarea', key: 'productDescription', labelKey: 'po.form.productDescription', disabled: !editable },
      { kind: 'number', key: 'qtyOrdered', labelKey: 'po.form.qty', min: 0.0001,
        required: md.mode === 'create', disabled: !editable },
      { kind: 'text', key: 'uom', labelKey: 'po.form.uom', disabled: !editable },
      { kind: 'number', key: 'priority', labelKey: 'po.form.priority', min: 0, disabled: !editable },
      { kind: 'datetime', key: 'plannedStartAt', labelKey: 'po.form.plannedStartAt', disabled: !editable },
      { kind: 'datetime', key: 'plannedEndAt', labelKey: 'po.form.plannedEndAt', disabled: !editable },
      { kind: 'datetime', key: 'dueAt', labelKey: 'po.form.dueAt', disabled: !editable },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, editable, productOptions, t],
  );

  /** 选中产品时自动带出产品描述（MDS 投影的 name）——与 MDS 页联动范式一致。 */
  const onFormChange = (patch: Record<string, unknown>) => {
    setForm((f) => {
      const next = { ...f, ...(patch as Partial<OrderFormState>) };
      if ('productCode' in patch && typeof patch.productCode === 'string') {
        const hit = (productsRes.data ?? []).find((p) => p.productCode === patch.productCode);
        if (hit && !next.productDescription) next.productDescription = hit.productName;
      }
      return next;
    });
  };

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      {md.selected.source === 'LOCAL' && md.selected.status === 'DRAFT' && (
        <Can perm={MES_PERMS.productOrder.update}>
          <CimButton size="small" disabled={actionBusy} onClick={() => void openEdit(md.selected!)}>
            {t('mes.common.edit')}
          </CimButton>
        </Can>
      )}
      <Can perm={MES_PERMS.productOrder.confirm}>
        <CimButton type="primary" size="small" disabled={md.selected.status !== 'DRAFT' && md.selected.status !== 'RECEIVED' || actionBusy}
          onClick={() => void act(() => api.confirmProductOrder(md.selected!.orderNo), 'po.action.confirmed')}>
          {t('po.action.confirm')}
        </CimButton>
      </Can>
      <Can perm={MES_PERMS.productOrder.cancel}>
        <CimButton size="small" danger disabled={['COMPLETED', 'CLOSED', 'CANCELLED'].includes(md.selected.status) || actionBusy}
          onClick={() => void act(() => api.cancelProductOrder(md.selected!.orderNo), 'po.action.cancelled')}>
          {t('po.action.cancel')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const selectedWoCount = md.selected
    ? (workOrdersRes.data ?? []).filter((w) => w.productOrderId === md.selected!.id).length
    : 0;

  return (
    <Page>
      <div className="op-layout">
        <DataTable<ProductOrderView>
          titleKey="po.title"
          subKey="po.desc"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'po.search' }}
          actions={
            <Can perm={MES_PERMS.productOrder.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>{t('mes.common.create')}</CimButton>
            </Can>
          }
          onRefresh={md.res.refresh}
          selectedKeys={md.checkedKeys}
          onSelectionChange={md.setCheckedKeys}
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
                  <h3 className="op-detail-title">{t('po.createTitle')}</h3>
                ) : (
                  <>
                    <h3 className="op-detail-title">{md.selected!.orderNo}</h3>
                    <span className={statusClass(md.selected!.status)}>{md.selected!.status}</span>
                    {md.selected!.source === 'ERP' && <span className="dim">{t('po.erpReadonly')}</span>}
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
                onChange={onFormChange}
                columns={2}
              />

              {md.mode === 'view' && md.selected && (
                <div className="pf-bind-section">
                  <h4 className="ov-section">{t('po.section.qty')}</h4>
                  <p className="dim">
                    {t('po.qtySummary', {
                      ordered: md.selected.qtyOrdered,
                      assigned: md.selected.qtyAssigned,
                      completed: md.selected.qtyCompleted,
                      scrapped: md.selected.qtyScrapped,
                      workOrders: selectedWoCount,
                    })}
                  </p>
                </div>
              )}
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
