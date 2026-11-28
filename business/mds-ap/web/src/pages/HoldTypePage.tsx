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
import type { HoldType } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * Hold 类型页（HoldTypePage）——Hold 类型 + 作用范围 + 放行条件矩阵（V40，GAP-05）。
 *
 * <p>主从结构（{@link useMasterDetail} 统一动线）。typeKey 固定七类建后不可改
 * （MES 按键引用）；scope 逗号串四级多选（LOT/WAFER/CARRIER/EQUIP）；放行条件 =
 * 角色集（空=任一授权者）+ MRB 开关 + OCAP 关闭开关。Hold 原因码挂 reason_code
 * 的 HOLD 子树（V16），Hold 执行/UnHold 动作归 MES。</p>
 */

/** 七类固定语义键（与后端 HoldTypeAdminService.TYPE_KEYS 对齐）。 */
const TYPE_KEYS = [
  { value: 'MAN', labelKey: 'mds.holdType.keyMan' },
  { value: 'AUTO', labelKey: 'mds.holdType.keyAuto' },
  { value: 'FUTURE', labelKey: 'mds.holdType.keyFuture' },
  { value: 'ENG', labelKey: 'mds.holdType.keyEng' },
  { value: 'QUAL', labelKey: 'mds.holdType.keyQual' },
  { value: 'CUST', labelKey: 'mds.holdType.keyCust' },
  { value: 'LOAN', labelKey: 'mds.holdType.keyLoan' },
];

/** 作用范围四级（checkbox 多选，提交拼逗号串）。 */
const SCOPES = ['LOT', 'WAFER', 'CARRIER', 'EQUIP'];

interface HoldTypeFormState {
  typeKey: string;
  typeName: string;
  scopeFlags: Record<string, boolean>;
  releaseRoles: string;
  requiresMrb: boolean;
  requiresOcapClosed: boolean;
  sortNo: string;
  enabled: boolean;
}

function parseScope(scope: string | undefined): Record<string, boolean> {
  const set = new Set((scope ?? '').split(',').map((s) => s.trim()).filter(Boolean));
  return Object.fromEntries(SCOPES.map((s) => [s, set.has(s)]));
}

function formFrom(row: HoldType | null): HoldTypeFormState {
  return {
    typeKey: row?.typeKey ?? '',
    typeName: row?.typeName ?? '',
    scopeFlags: parseScope(row?.scope),
    releaseRoles: row?.releaseRoles ?? '',
    requiresMrb: row?.requiresMrb ?? false,
    requiresOcapClosed: row?.requiresOcapClosed ?? false,
    sortNo: row?.sortNo != null ? String(row.sortNo) : '100',
    enabled: row?.enabled ?? true,
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

export default function HoldTypePage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [form, setForm] = useState<HoldTypeFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  const md = useMasterDetail<HoldType>({
    fetchList: (signal) => api.listHoldTypes(undefined, signal),
    remove: (id) => api.deleteHoldType(id),
    lockType: 'holdType',
    filter: (r, kw) =>
      r.typeKey.toLowerCase().includes(kw) || r.typeName.toLowerCase().includes(kw),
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

  const openEdit = async (row: HoldType) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const save = async () => {
    if (!form.typeName.trim()) {
      toast.error(t('mds.common.errNameRequired'));
      return;
    }
    const picked = SCOPES.filter((s) => form.scopeFlags[s]);
    if (!picked.length) {
      toast.error(t('mds.biz.holdType.scopeRequired'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        typeName: form.typeName.trim(),
        scope: picked.join(','),
        releaseRoles: form.releaseRoles.trim() || null,
        requiresMrb: form.requiresMrb,
        requiresOcapClosed: form.requiresOcapClosed,
        sortNo: form.sortNo === '' ? 100 : Number(form.sortNo),
        enabled: form.enabled,
      };
      const ret =
        md.mode === 'create'
          ? await api.createHoldType({ typeKey: form.typeKey.trim(), ...payload })
          : await api.updateHoldType(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const columns = useMemo<Array<DataTableColumn<HoldType>>>(
    () => [
      { key: 'typeKey', titleKey: 'mds.holdType.key', width: 110, mono: true },
      { key: 'typeName', titleKey: 'mds.holdType.name', width: 170, render: (r) => <span className="flow-name-main">{r.typeName}</span> },
      { key: 'scope', titleKey: 'mds.holdType.scope', width: 200, mono: true },
      { key: 'releaseRoles', titleKey: 'mds.holdType.releaseRoles', width: 170, mono: true, ellipsis: true, render: (r) => r.releaseRoles ?? '—' },
      {
        key: 'requiresMrb',
        titleKey: 'mds.holdType.requiresMrb',
        width: 120,
        render: (r) => (r.requiresMrb ? t('mds.common.yes') : '—'),
      },
      {
        key: 'requiresOcapClosed',
        titleKey: 'mds.holdType.requiresOcap',
        width: 150,
        render: (r) => (r.requiresOcapClosed ? t('mds.common.yes') : '—'),
      },
      { key: 'sortNo', titleKey: 'mds.holdType.sortNo', width: 90 },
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
      <Can perm={MDS_PERMS.holdType.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.holdType.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const fields = useMemo<Array<FormField<HoldTypeFormState>>>(
    () => [
      {
        kind: 'select',
        key: 'typeKey',
        labelKey: 'mds.holdType.key',
        hintKey: 'mds.holdType.keyHint',
        required: true,
        disabled: md.mode !== 'create',
        options: TYPE_KEYS.map((k) => ({ value: k.value, label: t(k.labelKey) })),
      },
      { kind: 'text', key: 'typeName', labelKey: 'mds.holdType.name', required: true },
      { kind: 'text', key: 'releaseRoles', labelKey: 'mds.holdType.releaseRoles', hintKey: 'mds.holdType.releaseRolesHint', mono: true },
      { kind: 'switch', key: 'requiresMrb', labelKey: 'mds.holdType.requiresMrb' },
      { kind: 'switch', key: 'requiresOcapClosed', labelKey: 'mds.holdType.requiresOcap' },
      { kind: 'number', key: 'sortNo', labelKey: 'mds.holdType.sortNo', min: 0 },
      { kind: 'switch', key: 'enabled', labelKey: 'mds.topo.status' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode],
  );

  const scopeLabel = (s: string) =>
    t(
      s === 'LOT'
        ? 'mds.holdType.scopeLot'
        : s === 'WAFER'
          ? 'mds.holdType.scopeWafer'
          : s === 'CARRIER'
            ? 'mds.holdType.scopeCarrier'
            : 'mds.holdType.scopeEquip',
    );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<HoldType>
          titleKey="mds.holdType.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.holdType.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.holdType.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.holdType.delete}>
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
                  <h3 className="op-detail-title">{t('mds.holdType.createTitle')}</h3>
                ) : (
                  <h3 className="op-detail-title">{md.selected!.typeKey}</h3>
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
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<HoldTypeFormState>) }))}
                columns={2}
              />

              {/* 作用范围四级多选（scopeFlags 折叠成 scope 逗号串，FormGrid checkbox 键约束不适配，独立渲染） */}
              <div style={{ marginTop: 8 }}>
                <div style={{ marginBottom: 4 }}>
                  {t('mds.holdType.scope')}
                  <span style={{ marginLeft: 8, opacity: 0.65, fontSize: 12 }}>{t('mds.holdType.scopeHint')}</span>
                </div>
                {SCOPES.map((s) => (
                  <label key={s} style={{ marginRight: 16, display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                    <input
                      type="checkbox"
                      checked={form.scopeFlags[s]}
                      disabled={md.mode === 'view'}
                      onChange={(e) =>
                        setForm((f) => ({ ...f, scopeFlags: { ...f.scopeFlags, [s]: e.target.checked } }))
                      }
                    />
                    <span>{scopeLabel(s)}</span>
                  </label>
                ))}
              </div>
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
