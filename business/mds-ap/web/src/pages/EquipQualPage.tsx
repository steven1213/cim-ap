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
import type { EquipQual } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * 设备资格矩阵页（EquipQualPage）——机台时效性运行许可（V41）。
 *
 * <p>主从结构（{@link useMasterDetail} 统一动线）。与 capability 的并存口径
 * （评审拍板）：capability=静态能跑，qual=时效性许可。维度 设备×配方×产品
 * （配方/产品可空=通用资格）；生效期成对且起早于止（后端守门）；过期动作
 * LOCK=锁机 / WARN=仅提示——运行时判定走 GET /equipment-quals/check，
 * 过期不落库改状态（无定时器依赖，历史记录始终可追溯）。</p>
 */

const STATES = [
  { value: 'QUALIFIED', labelKey: 'mds.equipQual.stateQualified' },
  { value: 'EXPIRED', labelKey: 'mds.equipQual.stateExpired' },
  { value: 'SUSPENDED', labelKey: 'mds.equipQual.stateSuspended' },
] as const;

const ACTIONS = [
  { value: 'LOCK', labelKey: 'mds.equipQual.expireLock' },
  { value: 'WARN', labelKey: 'mds.equipQual.expireWarn' },
] as const;

interface EquipQualFormState {
  equipmentId: string;
  recipeRef: string;
  productId: string;
  qualState: string;
  effectiveFrom: string;
  effectiveTo: string;
  expireAction: string;
  enabled: boolean;
}

function formFrom(row: EquipQual | null): EquipQualFormState {
  return {
    equipmentId: row?.equipmentId ?? '',
    recipeRef: row?.recipeRef ?? '',
    productId: row?.productId ?? '',
    qualState: row?.qualState ?? 'QUALIFIED',
    effectiveFrom: row?.effectiveFrom?.slice(0, 16) ?? '',
    effectiveTo: row?.effectiveTo?.slice(0, 16) ?? '',
    expireAction: row?.expireAction ?? 'LOCK',
    enabled: row?.enabled ?? true,
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

const stateLabel: Record<string, string> = {
  QUALIFIED: 'mds.equipQual.stateQualified',
  EXPIRED: 'mds.equipQual.stateExpired',
  SUSPENDED: 'mds.equipQual.stateSuspended',
};

export default function EquipQualPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [form, setForm] = useState<EquipQualFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  // 设备/产品下拉候选（进页拉一次；量级数百，直拉全量）
  const [equipments, setEquipments] = useState<Array<{ id: string; code: string; name: string }>>([]);
  const [products, setProducts] = useState<Array<{ id: string; code: string; name: string }>>([]);

  useEffect(() => {
    api.listEquipments().then((rows) => {
      setEquipments(rows.map((r) => ({ id: r.id, code: r.equipmentCode, name: r.equipmentName })));
    }).catch(() => setEquipments([]));
    api.listProducts().then((rows) => {
      setProducts(rows.map((r) => ({ id: r.id, code: r.productCode, name: r.productName })));
    }).catch(() => setProducts([]));
  }, []);

  const md = useMasterDetail<EquipQual>({
    fetchList: (signal) => api.listEquipQuals(undefined, signal),
    remove: (id) => api.deleteEquipQual(id),
    lockType: 'equipQual',
    filter: (r, kw) =>
      r.equipmentId.toLowerCase().includes(kw)
      || (r.recipeRef ?? '').toLowerCase().includes(kw),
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

  const openEdit = async (row: EquipQual) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.equipmentId) {
      toast.error(t('mds.equipQual.equipmentRequired'));
      return;
    }
    if (!form.effectiveFrom || !form.effectiveTo || form.effectiveFrom >= form.effectiveTo) {
      toast.error(t('mds.equipQual.timeRequired'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        equipmentId: form.equipmentId,
        recipeRef: form.recipeRef.trim() || null,
        productId: form.productId || null,
        qualState: form.qualState,
        effectiveFrom: form.effectiveFrom,
        effectiveTo: form.effectiveTo,
        expireAction: form.expireAction,
        enabled: form.enabled,
      };
      const ret =
        md.mode === 'create'
          ? await api.createEquipQual(payload)
          : await api.updateEquipQual(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  // 设备 id → code 回显映射
  const equipCode = useMemo(() => {
    const m = new Map<string, string>();
    equipments.forEach((e) => m.set(e.id, e.code));
    return m;
  }, [equipments]);

  const productCode = useMemo(() => {
    const m = new Map<string, string>();
    products.forEach((p) => m.set(p.id, p.code));
    return m;
  }, [products]);

  // 运行时态：SUSPENDED/EXPIRED（now 已过 effectiveTo）红标
  const runtimeExpired = (r: EquipQual) =>
    r.qualState === 'SUSPENDED' || (r.effectiveTo && Date.parse(r.effectiveTo) < Date.now());

  const columns = useMemo<Array<DataTableColumn<EquipQual>>>(
    () => [
      {
        key: 'equipmentId',
        titleKey: 'mds.equipQual.equipment',
        width: 140,
        mono: true,
        render: (r) => equipCode.get(r.equipmentId) ?? r.equipmentId,
      },
      { key: 'recipeRef', titleKey: 'mds.equipQual.recipeRef', width: 150, mono: true, render: (r) => r.recipeRef ?? '—' },
      {
        key: 'productId',
        titleKey: 'mds.equipQual.product',
        width: 130,
        mono: true,
        render: (r) => (r.productId ? productCode.get(r.productId) ?? r.productId : '—'),
      },
      {
        key: 'qualState',
        titleKey: 'mds.equipQual.state',
        width: 110,
        render: (r) => (
          <span className={runtimeExpired(r) ? 'flow-status flow-status-frozen' : 'flow-status flow-status-active'}>
            {t(stateLabel[r.qualState] ?? r.qualState)}
          </span>
        ),
      },
      { key: 'effectiveFrom', titleKey: 'mds.equipQual.effectiveFrom', width: 150, render: (r) => (r.effectiveFrom ?? '').replace('T', ' ') },
      { key: 'effectiveTo', titleKey: 'mds.equipQual.effectiveTo', width: 150, render: (r) => (r.effectiveTo ?? '').replace('T', ' ') },
      {
        key: 'expireAction',
        titleKey: 'mds.equipQual.expireAction',
        width: 100,
        render: (r) => (r.expireAction === 'LOCK' ? t('mds.equipQual.expireLock') : t('mds.equipQual.expireWarn')),
      },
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
    [t, equipCode, productCode],
  );

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MDS_PERMS.equipQual.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.equipQual.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const fields = useMemo<Array<FormField<EquipQualFormState>>>(
    () => [
      {
        kind: 'select',
        key: 'equipmentId',
        labelKey: 'mds.equipQual.equipment',
        required: true,
        disabled: md.mode !== 'create',
        showSearch: true,
        options: equipments.map((e) => ({ value: e.id, label: `${e.code} ${e.name}` })),
      },
      { kind: 'text', key: 'recipeRef', labelKey: 'mds.equipQual.recipeRef', hintKey: 'mds.equipQual.recipeRefHint', mono: true },
      {
        kind: 'select',
        key: 'productId',
        labelKey: 'mds.equipQual.product',
        hintKey: 'mds.equipQual.productHint',
        allowClear: true,
        showSearch: true,
        options: products.map((p) => ({ value: p.id, label: `${p.code} ${p.name}` })),
      },
      {
        kind: 'select',
        key: 'qualState',
        labelKey: 'mds.equipQual.state',
        options: STATES.map((s) => ({ value: s.value, label: t(s.labelKey) })),
      },
      { kind: 'datetime', key: 'effectiveFrom', labelKey: 'mds.equipQual.effectiveFrom', required: true },
      { kind: 'datetime', key: 'effectiveTo', labelKey: 'mds.equipQual.effectiveTo', required: true },
      {
        kind: 'select',
        key: 'expireAction',
        labelKey: 'mds.equipQual.expireAction',
        options: ACTIONS.map((a) => ({ value: a.value, label: t(a.labelKey) })),
      },
      { kind: 'switch', key: 'enabled', labelKey: 'mds.topo.status' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, equipments, products],
  );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<EquipQual>
          titleKey="mds.equipQual.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.equipQual.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.equipQual.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.equipQual.delete}>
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
                  <h3 className="op-detail-title">{t('mds.equipQual.createTitle')}</h3>
                ) : (
                  <h3 className="op-detail-title">{equipCode.get(md.selected!.equipmentId) ?? md.selected!.equipmentId}</h3>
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
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<EquipQualFormState>) }))}
                columns={2}
              />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
