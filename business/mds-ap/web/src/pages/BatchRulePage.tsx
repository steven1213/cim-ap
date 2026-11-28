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
import * as api from '@/lib/mdsApi';
import { MDS_PERMS } from '@/lib/permCodes';
import { useMasterDetail, type DetailMode } from '@/lib/useMasterDetail';
import type { BatchRule, Product } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * 合批对齐规则页（BatchRulePage）——产品维合批判定口径源（V40，GAP-03）。
 *
 * <p>主从结构（{@link useMasterDetail} 统一动线）。一个产品一条规则（后端守门）；
 * 对齐口径 SAME_NODE（同流程同节点）/ SAME_STEP_TYPE（同工序类型）；数量守恒开关
 * 与尾批阈值是 MES 拆合批的判定口径，执行事务归 MES。</p>
 */

const ALIGN_MODES = [
  { value: 'SAME_NODE', labelKey: 'mds.batchRule.alignSameNode' },
  { value: 'SAME_STEP_TYPE', labelKey: 'mds.batchRule.alignSameStepType' },
];

const NO_PRODUCTS: Product[] = [];

interface BatchRuleFormState {
  ruleCode: string;
  productId: string;
  alignMode: string;
  keepQtyBalance: boolean;
  tailendMinQty: string;
  enabled: boolean;
}

function formFrom(row: BatchRule | null): BatchRuleFormState {
  return {
    ruleCode: row?.ruleCode ?? '',
    productId: row?.productId ?? '',
    alignMode: row?.alignMode ?? 'SAME_NODE',
    keepQtyBalance: row?.keepQtyBalance ?? true,
    tailendMinQty: row?.tailendMinQty != null ? String(row.tailendMinQty) : '',
    enabled: row?.enabled ?? true,
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

export default function BatchRulePage() {
  const { t } = useTranslation();
  const toast = useToast();

  const prodRes = useResource(({ signal }) => api.listProducts(undefined, signal));
  const productOptions = useMemo(
    () =>
      (prodRes.data ?? NO_PRODUCTS).map((p) => ({
        value: p.id,
        label: `${p.productCode} ${p.productName}`,
      })),
    [prodRes.data],
  );

  const [form, setForm] = useState<BatchRuleFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  const md = useMasterDetail<BatchRule>({
    fetchList: (signal) => api.listBatchRules(undefined, signal),
    remove: (id) => api.deleteBatchRule(id),
    lockType: 'batchRule',
    filter: (r, kw) =>
      r.ruleCode.toLowerCase().includes(kw) ||
      (r.productCode ?? '').toLowerCase().includes(kw),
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

  const openEdit = async (row: BatchRule) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.productId) {
      toast.error(t('mds.batchRule.productRequired'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        productId: form.productId,
        alignMode: form.alignMode,
        keepQtyBalance: form.keepQtyBalance,
        tailendMinQty: form.tailendMinQty === '' ? null : Number(form.tailendMinQty),
        enabled: form.enabled,
      };
      const ret =
        md.mode === 'create'
          ? await api.createBatchRule({ ruleCode: form.ruleCode.trim(), ...payload })
          : await api.updateBatchRule(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<BatchRule>>>(
    () => [
      { key: 'ruleCode', titleKey: 'mds.batchRule.code', width: 130, mono: true },
      { key: 'productCode', titleKey: 'mds.batchRule.product', width: 180, render: (r) => (
        <span className="flow-name-main">
          {r.productCode ? `${r.productCode} ${r.productName ?? ''}` : '—'}
        </span>
      ) },
      { key: 'alignMode', titleKey: 'mds.batchRule.alignMode', width: 160, render: (r) =>
        r.alignMode === 'SAME_NODE' ? t('mds.batchRule.alignSameNode') : t('mds.batchRule.alignSameStepType') },
      {
        key: 'keepQtyBalance',
        titleKey: 'mds.batchRule.keepQtyBalance',
        width: 120,
        render: (r) => (r.keepQtyBalance ? t('mds.common.yes') : t('mds.common.no')),
      },
      { key: 'tailendMinQty', titleKey: 'mds.batchRule.tailend', width: 140, render: (r) => r.tailendMinQty ?? '—' },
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
      <Can perm={MDS_PERMS.batchRule.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.batchRule.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const fields = useMemo<Array<FormField<BatchRuleFormState>>>(
    () => [
      { kind: 'text', key: 'ruleCode', labelKey: 'mds.batchRule.code', mono: true, disabled: md.mode !== 'create', required: md.mode === 'create' },
      {
        kind: 'select',
        key: 'productId',
        labelKey: 'mds.batchRule.product',
        required: true,
        showSearch: true,
        disabled: md.mode === 'edit',
        options: productOptions,
      },
      {
        kind: 'select',
        key: 'alignMode',
        labelKey: 'mds.batchRule.alignMode',
        options: ALIGN_MODES.map((m) => ({ value: m.value, label: t(m.labelKey) })),
      },
      { kind: 'switch', key: 'keepQtyBalance', labelKey: 'mds.batchRule.keepQtyBalance' },
      { kind: 'number', key: 'tailendMinQty', labelKey: 'mds.batchRule.tailend', hintKey: 'mds.batchRule.tailendHint', min: 0 },
      { kind: 'switch', key: 'enabled', labelKey: 'mds.topo.status' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, productOptions],
  );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<BatchRule>
          titleKey="mds.batchRule.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.batchRule.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.batchRule.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.batchRule.delete}>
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
                  <h3 className="op-detail-title">{t('mds.batchRule.createTitle')}</h3>
                ) : (
                  <h3 className="op-detail-title">{md.selected!.ruleCode}</h3>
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
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<BatchRuleFormState>) }))}
                columns={2}
              />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
