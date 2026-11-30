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
import type { MaterialAlias } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * 物料别名页（MaterialAliasPage）——耗材三套料号映射桥（V42 评审 P2）。
 *
 * <p>主从结构（{@link useMasterDetail} 统一动线）。aliasType ERP/VENDOR/INTERNAL
 * 固定枚举；同一耗材同类型下可挂多个别名（三元唯一守门）；aliasCode 建后不可改
 * （外部体系引用锚点）。MES/ERP 对接按 aliasCode 反查耗材。</p>
 */

const ALIAS_TYPES = [
  { value: 'ERP', labelKey: 'mds.alias.typeErp' },
  { value: 'VENDOR', labelKey: 'mds.alias.typeVendor' },
  { value: 'INTERNAL', labelKey: 'mds.alias.typeInternal' },
] as const;

const typeLabel: Record<string, string> = {
  ERP: 'mds.alias.typeErp',
  VENDOR: 'mds.alias.typeVendor',
  INTERNAL: 'mds.alias.typeInternal',
};

interface AliasFormState {
  consumableId: string;
  aliasType: string;
  aliasCode: string;
}

function formFrom(row: MaterialAlias | null): AliasFormState {
  return {
    consumableId: row?.consumableId ?? '',
    aliasType: row?.aliasType ?? 'ERP',
    aliasCode: row?.aliasCode ?? '',
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

export default function MaterialAliasPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [form, setForm] = useState<AliasFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  // 耗材下拉候选（进页拉一次；量大可后续接 keyword 搜索）
  const [consumables, setConsumables] = useState<Array<{ id: string; code: string; name: string }>>([]);
  useEffect(() => {
    api.listConsumables().then((rows) => {
      setConsumables(rows.map((r) => ({ id: r.id, code: r.consCode, name: r.consName })));
    }).catch(() => setConsumables([]));
  }, []);

  const md = useMasterDetail<MaterialAlias>({
    fetchList: (signal) => api.listMaterialAliases(undefined, signal),
    remove: (id) => api.deleteMaterialAlias(id),
    lockType: 'materialAlias',
    filter: (r, kw) =>
      r.aliasCode.toLowerCase().includes(kw)
      || (r.consCode ?? '').toLowerCase().includes(kw),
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

  const openEdit = async (row: MaterialAlias) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.consumableId) {
      toast.error(t('mds.alias.consumableRequired'));
      return;
    }
    if (!form.aliasCode.trim()) {
      toast.error(t('mds.alias.codeRequired'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        consumableId: form.consumableId,
        aliasType: form.aliasType,
        aliasCode: form.aliasCode.trim(),
      };
      const ret =
        md.mode === 'create'
          ? await api.createMaterialAlias(payload)
          : await api.updateMaterialAlias(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const consCode = useMemo(() => {
    const m = new Map<string, string>();
    consumables.forEach((c) => m.set(c.id, c.code));
    return m;
  }, [consumables]);

  const columns = useMemo<Array<DataTableColumn<MaterialAlias>>>(
    () => [
      {
        key: 'consumableId',
        titleKey: 'mds.alias.consumable',
        width: 160,
        mono: true,
        render: (r) => r.consCode ?? consCode.get(r.consumableId) ?? '…',
      },
      {
        key: 'aliasType',
        titleKey: 'mds.alias.type',
        width: 110,
        render: (r) => (
          <span className="flow-status flow-status-active">{t(typeLabel[r.aliasType] ?? r.aliasType)}</span>
        ),
      },
      { key: 'aliasCode', titleKey: 'mds.alias.code', width: 200, mono: true },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [t, consCode],
  );

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MDS_PERMS.materialAlias.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.materialAlias.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const fields = useMemo<Array<FormField<AliasFormState>>>(
    () => [
      {
        kind: 'select',
        key: 'consumableId',
        labelKey: 'mds.alias.consumable',
        required: true,
        showSearch: true,
        options: consumables.map((c) => ({ value: c.id, label: `${c.code} ${c.name}` })),
      },
      {
        kind: 'select',
        key: 'aliasType',
        labelKey: 'mds.alias.type',
        required: true,
        options: ALIAS_TYPES.map((tp) => ({ value: tp.value, label: t(tp.labelKey) })),
      },
      { kind: 'text', key: 'aliasCode', labelKey: 'mds.alias.code', hintKey: 'mds.alias.codeHint', mono: true, required: true },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [consumables],
  );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<MaterialAlias>
          titleKey="mds.alias.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.alias.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.materialAlias.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.materialAlias.delete}>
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
                  <h3 className="op-detail-title">{t('mds.alias.createTitle')}</h3>
                ) : (
                  <h3 className="op-detail-title">{md.selected!.aliasCode}</h3>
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
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<AliasFormState>) }))}
                columns={2}
              />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
