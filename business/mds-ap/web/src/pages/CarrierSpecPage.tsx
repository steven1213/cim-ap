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
  useDict,
  useToast,
  type DataTableColumn,
  type FormField,
} from '@cim/ui';
import * as api from '@/lib/mdsApi';
import { MDS_PERMS } from '@/lib/permCodes';
import { useMasterDetail, type DetailMode } from '@/lib/useMasterDetail';
import type { CarrierSpec } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * 载具规格（CarrierSpecPage）——规格层主数据（V45 域重写）。
 *
 * <p>两层架构：规格层归 MDS（本页维护类型/尺寸/槽数与三大寿命阈值），逐台实例
 * 归 MES（mes_carrier，批量创建/绑定/清洗在 MES 侧）。阈值随
 * {@code mds.carrier.spec.changed} 单向下发 MES 投影，MES 绑定守门实时读投影。
 * 布局为「左列表 + 右详情」主从结构（{@link useMasterDetail} 统一动线）；
 * specCode 参与 MES 载具号生成（{prefix}{spec_code}-{流水}），建后不可改。</p>
 */

interface SpecFormState {
  specCode: string;
  specName: string;
  carrierType: string;
  waferSize: string;
  capacity: string;
  cleanLimit: string;
  useCountLimit: string;
  usageTimeLimitMinutes: string;
  enabled: boolean;
}

function formFrom(row: CarrierSpec | null): SpecFormState {
  return {
    specCode: row?.specCode ?? '',
    specName: row?.specName ?? '',
    carrierType: row?.carrierType ?? '',
    waferSize: row?.waferSize ?? '',
    capacity: row?.capacity != null ? String(row.capacity) : '',
    cleanLimit: row?.cleanLimit != null ? String(row.cleanLimit) : '',
    useCountLimit: row?.useCountLimit != null ? String(row.useCountLimit) : '',
    usageTimeLimitMinutes: row?.usageTimeLimitMinutes != null ? String(row.usageTimeLimitMinutes) : '',
    enabled: row?.enabled ?? true,
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

const numOrNull = (v: string) => (v === '' ? null : Number(v));

export default function CarrierSpecPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const typeDict = useDict('mds.carrier_type');

  const [form, setForm] = useState<SpecFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  const md = useMasterDetail<CarrierSpec>({
    fetchList: (signal) => api.listCarrierSpecs(undefined, signal),
    remove: (id) => api.deleteCarrierSpec(id),
    lockType: 'carrier_spec',
    filter: (r, kw) =>
      r.specCode.toLowerCase().includes(kw) || r.specName.toLowerCase().includes(kw),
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

  const openEdit = async (row: CarrierSpec) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.specName.trim()) {
      toast.error(t('mds.common.errNameRequired'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        specName: form.specName.trim(),
        carrierType: form.carrierType || null,
        waferSize: form.waferSize || null,
        capacity: numOrNull(form.capacity),
        cleanLimit: numOrNull(form.cleanLimit),
        useCountLimit: numOrNull(form.useCountLimit),
        usageTimeLimitMinutes: numOrNull(form.usageTimeLimitMinutes),
        enabled: form.enabled,
      };
      const ret =
        md.mode === 'create'
          ? await api.createCarrierSpec({ specCode: form.specCode.trim(), ...payload })
          : await api.updateCarrierSpec(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<CarrierSpec>>>(
    () => [
      { key: 'specCode', titleKey: 'mds.carrier.code', width: 120, mono: true },
      { key: 'specName', titleKey: 'mds.carrier.name', width: 200, ellipsis: true, render: (r) => <span className="flow-name-main">{r.specName}</span> },
      { key: 'carrierType', titleKey: 'mds.carrier.type', width: 110, render: (r) => r.carrierType ?? '—' },
      { key: 'waferSize', titleKey: 'mds.carrier.waferSize', width: 100, render: (r) => (r.waferSize ? `${r.waferSize}"` : '—') },
      { key: 'capacity', titleKey: 'mds.carrier.capacity', width: 90, render: (r) => r.capacity ?? '—' },
      { key: 'cleanLimit', titleKey: 'mds.carrier.cleanLimit', width: 100, render: (r) => r.cleanLimit ?? '—' },
      { key: 'useCountLimit', titleKey: 'mds.carrier.useCountLimit', width: 110, render: (r) => r.useCountLimit ?? '—' },
      { key: 'usageTimeLimitMinutes', titleKey: 'mds.carrier.timeLimit', width: 130, render: (r) => (r.usageTimeLimitMinutes != null ? `${r.usageTimeLimitMinutes}` : '—') },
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
      <Can perm={MDS_PERMS.carrierSpec.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.carrierSpec.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const fields = useMemo<Array<FormField<SpecFormState>>>(
    () => [
      { kind: 'text', key: 'specCode', labelKey: 'mds.carrier.code', mono: true, disabled: md.mode !== 'create', required: md.mode === 'create', hint: md.mode === 'create' ? t('mds.carrier.specCodeHint') : undefined },
      { kind: 'text', key: 'specName', labelKey: 'mds.carrier.name', required: true },
      {
        kind: 'select',
        key: 'carrierType',
        labelKey: 'mds.carrier.type',
        allowClear: true,
        options: typeDict.items.filter((i) => !i.disabled).map((i) => ({ value: i.value, label: i.label })),
      },
      { kind: 'select', key: 'waferSize', labelKey: 'mds.carrier.waferSize', dict: 'mds.wafer_size', allowClear: true },
      { kind: 'number', key: 'capacity', labelKey: 'mds.carrier.capacity', min: 0 },
      { kind: 'number', key: 'cleanLimit', labelKey: 'mds.carrier.cleanLimit', min: 0, hint: t('mds.carrier.cleanLimitHint') },
      { kind: 'number', key: 'useCountLimit', labelKey: 'mds.carrier.useCountLimit', min: 0, hint: t('mds.carrier.useCountLimitHint') },
      { kind: 'number', key: 'usageTimeLimitMinutes', labelKey: 'mds.carrier.timeLimit', min: 0, hint: t('mds.carrier.timeLimitHint') },
      { kind: 'switch', key: 'enabled', labelKey: 'mds.topo.status' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, typeDict.items, t],
  );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<CarrierSpec>
          titleKey="mds.carrier.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.carrier.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.carrierSpec.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.carrierSpec.delete}>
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
                  <h3 className="op-detail-title">{t('mds.carrier.createTitle')}</h3>
                ) : (
                  <>
                    <h3 className="op-detail-title">{md.selected!.specCode}</h3>
                    <span className={md.selected!.enabled ? 'flow-status flow-status-active' : 'flow-status flow-status-disabled'}>
                      {md.selected!.enabled ? t('mds.topo.enabled') : t('mds.topo.disabled')}
                    </span>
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
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<SpecFormState>) }))}
                columns={2}
              />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
