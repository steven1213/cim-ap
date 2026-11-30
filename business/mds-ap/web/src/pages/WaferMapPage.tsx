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
import type { WaferMapTemplate } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * Wafer Map 模板页（WaferMapPage）——E142/E85 最小集（V44 收官轮）。
 *
 * <p>主从结构（{@link useMasterDetail} 统一动线）。主数据只管「模板怎么画格子」：
 * die 网格行×列（1 = 整片单 die 退化形态）+ 可选 die 尺寸 + 边缘方向
 * （NOTCH/FLAT）+ die 原点四角；gooddie 位图/映射本体归运行域。
 * templateCode 建后不可改（运行域引用锚点）。</p>
 */

const NOTCH_OPTIONS = [
  { value: 'NOTCH', labelKey: 'mds.waferMap.notch' },
  { value: 'FLAT', labelKey: 'mds.waferMap.flat' },
] as const;

const ORIGIN_OPTIONS = [
  { value: 'UPPER_LEFT', labelKey: 'mds.waferMap.originUL' },
  { value: 'UPPER_RIGHT', labelKey: 'mds.waferMap.originUR' },
  { value: 'LOWER_LEFT', labelKey: 'mds.waferMap.originLL' },
  { value: 'LOWER_RIGHT', labelKey: 'mds.waferMap.originLR' },
] as const;

const notchLabel: Record<string, string> = {
  NOTCH: 'mds.waferMap.notch',
  FLAT: 'mds.waferMap.flat',
};

const originLabel: Record<string, string> = {
  UPPER_LEFT: 'mds.waferMap.originUL',
  UPPER_RIGHT: 'mds.waferMap.originUR',
  LOWER_LEFT: 'mds.waferMap.originLL',
  LOWER_RIGHT: 'mds.waferMap.originLR',
};

interface WaferMapFormState {
  templateCode: string;
  templateName: string;
  waferSize: string;
  gridRows: string;
  gridCols: string;
  dieWidthUm: string;
  dieHeightUm: string;
  notchOrFlat: string;
  dieOrigin: string;
  enabled: boolean;
}

function formFrom(row: WaferMapTemplate | null): WaferMapFormState {
  return {
    templateCode: row?.templateCode ?? '',
    templateName: row?.templateName ?? '',
    waferSize: row?.waferSize ?? '',
    gridRows: row?.gridRows != null ? String(row.gridRows) : '',
    gridCols: row?.gridCols != null ? String(row.gridCols) : '',
    dieWidthUm: row?.dieWidthUm != null ? String(row.dieWidthUm) : '',
    dieHeightUm: row?.dieHeightUm != null ? String(row.dieHeightUm) : '',
    notchOrFlat: row?.notchOrFlat ?? '',
    dieOrigin: row?.dieOrigin ?? '',
    enabled: row?.enabled ?? true,
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

export default function WaferMapPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [form, setForm] = useState<WaferMapFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  const md = useMasterDetail<WaferMapTemplate>({
    fetchList: (signal) => api.listWaferMaps(undefined, signal),
    remove: (id) => api.deleteWaferMap(id),
    lockType: 'waferMap',
    filter: (r, kw) =>
      r.templateCode.toLowerCase().includes(kw)
      || r.templateName.toLowerCase().includes(kw),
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

  const openEdit = async (row: WaferMapTemplate) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.templateCode.trim()) {
      toast.error(t('mds.waferMap.codeRequired'));
      return;
    }
    if (!form.templateName.trim()) {
      toast.error(t('mds.common.errNameRequired'));
      return;
    }
    const rows = Number(form.gridRows);
    const cols = Number(form.gridCols);
    if (!Number.isInteger(rows) || rows < 1 || rows > 256 || !Number.isInteger(cols) || cols < 1 || cols > 256) {
      toast.error(t('mds.waferMap.gridRequired'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        templateCode: form.templateCode.trim(),
        templateName: form.templateName.trim(),
        waferSize: form.waferSize || null,
        gridRows: rows,
        gridCols: cols,
        dieWidthUm: form.dieWidthUm === '' ? null : Number(form.dieWidthUm),
        dieHeightUm: form.dieHeightUm === '' ? null : Number(form.dieHeightUm),
        notchOrFlat: form.notchOrFlat || null,
        dieOrigin: form.dieOrigin || null,
        enabled: form.enabled,
      };
      const ret =
        md.mode === 'create'
          ? await api.createWaferMap(payload)
          : await api.updateWaferMap(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<WaferMapTemplate>>>(
    () => [
      { key: 'templateCode', titleKey: 'mds.waferMap.code', width: 150, mono: true },
      { key: 'templateName', titleKey: 'mds.waferMap.name', width: 220, ellipsis: true, render: (r) => <span className="flow-name-main">{r.templateName}</span> },
      { key: 'waferSize', titleKey: 'mds.waferMap.waferSize', width: 90, render: (r) => (r.waferSize ? `${r.waferSize}"` : '—') },
      {
        key: 'grid',
        titleKey: 'mds.waferMap.gridRows',
        width: 110,
        mono: true,
        render: (r) => `${r.gridRows} × ${r.gridCols}`,
      },
      {
        key: 'dieSize',
        titleKey: 'mds.waferMap.dieWidth',
        width: 130,
        render: (r) => (r.dieWidthUm != null && r.dieHeightUm != null ? `${r.dieWidthUm}×${r.dieHeightUm}` : '—'),
      },
      {
        key: 'notchOrFlat',
        titleKey: 'mds.waferMap.notchOrFlat',
        width: 110,
        render: (r) => (r.notchOrFlat ? t(notchLabel[r.notchOrFlat] ?? r.notchOrFlat) : '—'),
      },
      {
        key: 'dieOrigin',
        titleKey: 'mds.waferMap.dieOrigin',
        width: 100,
        render: (r) => (r.dieOrigin ? t(originLabel[r.dieOrigin] ?? r.dieOrigin) : '—'),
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
    [t],
  );

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MDS_PERMS.waferMap.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.waferMap.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const fields = useMemo<Array<FormField<WaferMapFormState>>>(
    () => [
      { kind: 'text', key: 'templateCode', labelKey: 'mds.waferMap.code', hintKey: 'mds.waferMap.codeHint', mono: true, required: true, disabled: md.mode !== 'create' },
      { kind: 'text', key: 'templateName', labelKey: 'mds.waferMap.name', required: true },
      { kind: 'select', key: 'waferSize', labelKey: 'mds.waferMap.waferSize', dict: 'mds.wafer_size', allowClear: true },
      { kind: 'number', key: 'gridRows', labelKey: 'mds.waferMap.gridRows', min: 1, max: 256, required: true },
      { kind: 'number', key: 'gridCols', labelKey: 'mds.waferMap.gridCols', min: 1, max: 256, required: true },
      { kind: 'number', key: 'dieWidthUm', labelKey: 'mds.waferMap.dieWidth', min: 1 },
      { kind: 'number', key: 'dieHeightUm', labelKey: 'mds.waferMap.dieHeight', min: 1 },
      {
        kind: 'select',
        key: 'notchOrFlat',
        labelKey: 'mds.waferMap.notchOrFlat',
        allowClear: true,
        options: NOTCH_OPTIONS.map((o) => ({ value: o.value, label: t(o.labelKey) })),
      },
      {
        kind: 'select',
        key: 'dieOrigin',
        labelKey: 'mds.waferMap.dieOrigin',
        allowClear: true,
        options: ORIGIN_OPTIONS.map((o) => ({ value: o.value, label: t(o.labelKey) })),
      },
      { kind: 'switch', key: 'enabled', labelKey: 'mds.topo.status' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode],
  );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<WaferMapTemplate>
          titleKey="mds.waferMap.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.waferMap.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.waferMap.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.waferMap.delete}>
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
                  <h3 className="op-detail-title">{t('mds.waferMap.createTitle')}</h3>
                ) : (
                  <h3 className="op-detail-title">{md.selected!.templateCode}</h3>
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
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<WaferMapFormState>) }))}
                columns={2}
              />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
