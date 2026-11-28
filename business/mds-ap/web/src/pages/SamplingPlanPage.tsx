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
import type { SamplingPlan } from '@/types';
import GuideBar from '@/components/GuideBar';

/**
 * 抽检计划页（SamplingPlanPage）——检验/量测的触发与抽片口径源（V41，GAP-08）。
 *
 * <p>主从结构（{@link useMasterDetail} 统一动线）。level LOT/WAFER/WAFER_SET；
 * 频率三类（每 N 批 / 按机台计频 / 时间间隔）；抽片规则四类 + pickValue；
 * 绑定检验标准（V33）与 EDC 参数集（V28）均可空。执行计数与触发归 MES，
 * MDS 只存口径。EVERY_N_LOTS/BY_INTERVAL 必须配频率值、RANDOM/FIRST_LAST/
 * BY_SLOT 必须配抽片参数（后端守门，前端同口径前置校验）。</p>
 */

const LEVELS = [
  { value: 'LOT', labelKey: 'mds.sampling.levelLot' },
  { value: 'WAFER', labelKey: 'mds.sampling.levelWafer' },
  { value: 'WAFER_SET', labelKey: 'mds.sampling.levelWaferSet' },
] as const;

const FREQS = [
  { value: 'EVERY_N_LOTS', labelKey: 'mds.sampling.freqEveryN' },
  { value: 'BY_EQUIP', labelKey: 'mds.sampling.freqByEquip' },
  { value: 'BY_INTERVAL', labelKey: 'mds.sampling.freqByInterval' },
] as const;

const PICKS = [
  { value: 'FIXED', labelKey: 'mds.sampling.pickFixed' },
  { value: 'RANDOM', labelKey: 'mds.sampling.pickRandom' },
  { value: 'FIRST_LAST', labelKey: 'mds.sampling.pickFirstLast' },
  { value: 'BY_SLOT', labelKey: 'mds.sampling.pickBySlot' },
] as const;

const levelLabel: Record<string, string> = {
  LOT: 'mds.sampling.levelLot',
  WAFER: 'mds.sampling.levelWafer',
  WAFER_SET: 'mds.sampling.levelWaferSet',
};

const freqLabel: Record<string, string> = {
  EVERY_N_LOTS: 'mds.sampling.freqEveryN',
  BY_EQUIP: 'mds.sampling.freqByEquip',
  BY_INTERVAL: 'mds.sampling.freqByInterval',
};

const pickLabel: Record<string, string> = {
  FIXED: 'mds.sampling.pickFixed',
  RANDOM: 'mds.sampling.pickRandom',
  FIRST_LAST: 'mds.sampling.pickFirstLast',
  BY_SLOT: 'mds.sampling.pickBySlot',
};

interface SamplingFormState {
  planCode: string;
  planName: string;
  level: string;
  frequencyType: string;
  frequencyValue: string;
  pickRule: string;
  pickValue: string;
  inspectionStdId: string;
  edcParamSetId: string;
  tightenOnFail: boolean;
  enabled: boolean;
}

function formFrom(row: SamplingPlan | null): SamplingFormState {
  return {
    planCode: row?.planCode ?? '',
    planName: row?.planName ?? '',
    level: row?.level ?? 'LOT',
    frequencyType: row?.frequencyType ?? 'EVERY_N_LOTS',
    frequencyValue: row?.frequencyValue != null ? String(row.frequencyValue) : '',
    pickRule: row?.pickRule ?? 'FIXED',
    pickValue: row?.pickValue != null ? String(row.pickValue) : '',
    inspectionStdId: row?.inspectionStdId ?? '',
    edcParamSetId: row?.edcParamSetId ?? '',
    tightenOnFail: row?.tightenOnFail ?? false,
    enabled: row?.enabled ?? true,
  };
}

const EMPTY_JSON = JSON.stringify(formFrom(null));

export default function SamplingPlanPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [form, setForm] = useState<SamplingFormState>(() => formFrom(null));
  const initialJsonRef = useRef(EMPTY_JSON);
  const modeRef = useRef<DetailMode>('view');

  // 绑定下拉候选：检验标准 + EDC 参数集（进页拉一次）
  const [stds, setStds] = useState<Array<{ id: string; code: string; name: string }>>([]);
  const [paramSets, setParamSets] = useState<Array<{ id: string; code: string; name: string }>>([]);

  useEffect(() => {
    api.listInspectionStds().then((rows) => {
      setStds(rows.map((r) => ({ id: r.id, code: r.stdCode, name: r.stdName })));
    }).catch(() => setStds([]));
    api.listEdcParamSets().then((rows) => {
      setParamSets(rows.map((r) => ({ id: r.id, code: r.setCode, name: r.setName ?? '' })));
    }).catch(() => setParamSets([]));
  }, []);

  const md = useMasterDetail<SamplingPlan>({
    fetchList: (signal) => api.listSamplingPlans(undefined, signal),
    remove: (id) => api.deleteSamplingPlan(id),
    lockType: 'samplingPlan',
    filter: (r, kw) =>
      r.planCode.toLowerCase().includes(kw) || r.planName.toLowerCase().includes(kw),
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

  const openEdit = async (row: SamplingPlan) => {
    if (!(await md.enterEdit(row))) return;
    setForm(formFrom(row));
    initialJsonRef.current = JSON.stringify(formFrom(row));
  };

  const needFreqValue = form.frequencyType !== 'BY_EQUIP';
  const needPickValue = form.pickRule !== 'FIXED';

  const save = async () => {
    if (!form.planName.trim()) {
      toast.error(t('mds.sampling.nameRequired'));
      return;
    }
    if (needFreqValue && (form.frequencyValue === '' || Number(form.frequencyValue) <= 0)) {
      toast.error(t('mds.sampling.freqValueHint'));
      return;
    }
    if (needPickValue && (form.pickValue === '' || Number(form.pickValue) <= 0)) {
      toast.error(t('mds.sampling.pickValueHint'));
      return;
    }
    md.setBusy(true);
    try {
      const payload = {
        planName: form.planName.trim(),
        level: form.level,
        frequencyType: form.frequencyType,
        frequencyValue: needFreqValue ? Number(form.frequencyValue) : null,
        pickRule: form.pickRule,
        pickValue: needPickValue ? Number(form.pickValue) : null,
        inspectionStdId: form.inspectionStdId || null,
        edcParamSetId: form.edcParamSetId || null,
        tightenOnFail: form.tightenOnFail,
        enabled: form.enabled,
      };
      const ret =
        md.mode === 'create'
          ? await api.createSamplingPlan({ planCode: form.planCode.trim(), ...payload })
          : await api.updateSamplingPlan(md.selected!.id, payload);
      toast.success(t('mds.common.saved'));
      md.saved(ret.id);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      md.setBusy(false);
    }
  };

  const stdCode = useMemo(() => {
    const m = new Map<string, string>();
    stds.forEach((s) => m.set(s.id, s.code));
    return m;
  }, [stds]);

  const setCode = useMemo(() => {
    const m = new Map<string, string>();
    paramSets.forEach((s) => m.set(s.id, s.code));
    return m;
  }, [paramSets]);

  const columns = useMemo<Array<DataTableColumn<SamplingPlan>>>(
    () => [
      { key: 'planCode', titleKey: 'mds.sampling.code', width: 130, mono: true },
      { key: 'planName', titleKey: 'mds.sampling.name', width: 170, render: (r) => <span className="flow-name-main">{r.planName}</span> },
      { key: 'level', titleKey: 'mds.sampling.level', width: 100, render: (r) => t(levelLabel[r.level] ?? r.level) },
      {
        key: 'frequencyType',
        titleKey: 'mds.sampling.freqType',
        width: 150,
        render: (r) => (r.frequencyValue != null ? `${t(freqLabel[r.frequencyType] ?? r.frequencyType)} × ${r.frequencyValue}` : t(freqLabel[r.frequencyType] ?? r.frequencyType)),
      },
      { key: 'pickRule', titleKey: 'mds.sampling.pickRule', width: 120, render: (r) => (r.pickValue != null ? `${t(pickLabel[r.pickRule] ?? r.pickRule)} (${r.pickValue})` : t(pickLabel[r.pickRule] ?? r.pickRule)) },
      { key: 'inspectionStdId', titleKey: 'mds.sampling.inspectionStd', width: 140, mono: true, render: (r) => (r.inspectionStdId ? stdCode.get(r.inspectionStdId) ?? '…' : '—') },
      { key: 'edcParamSetId', titleKey: 'mds.sampling.edcParamSet', width: 140, mono: true, render: (r) => (r.edcParamSetId ? setCode.get(r.edcParamSetId) ?? '…' : '—') },
      {
        key: 'tightenOnFail',
        titleKey: 'mds.sampling.tightenOnFail',
        width: 110,
        render: (r) => (r.tightenOnFail ? <span className="flow-status flow-status-frozen">{t('mds.common.yes')}</span> : '—'),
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
    [t, stdCode, setCode],
  );

  const headerActions = md.mode === 'view' && md.selected ? (
    <>
      <Can perm={MDS_PERMS.samplingPlan.update}>
        <CimButton type="primary" size="small" onClick={() => void openEdit(md.selected!)}>
          {t('mds.common.edit')}
        </CimButton>
      </Can>
      <Can perm={MDS_PERMS.samplingPlan.delete}>
        <CimButton size="small" danger onClick={() => void md.doDelete(md.selected!)}>
          {t('mds.common.delete')}
        </CimButton>
      </Can>
    </>
  ) : null;

  const fields = useMemo<Array<FormField<SamplingFormState>>>(
    () => [
      { kind: 'text', key: 'planCode', labelKey: 'mds.sampling.code', mono: true, disabled: md.mode !== 'create', required: md.mode === 'create' },
      { kind: 'text', key: 'planName', labelKey: 'mds.sampling.name', required: true },
      {
        kind: 'select',
        key: 'level',
        labelKey: 'mds.sampling.level',
        options: LEVELS.map((l) => ({ value: l.value, label: t(l.labelKey) })),
      },
      {
        kind: 'select',
        key: 'frequencyType',
        labelKey: 'mds.sampling.freqType',
        options: FREQS.map((f) => ({ value: f.value, label: t(f.labelKey) })),
      },
      { kind: 'number', key: 'frequencyValue', labelKey: 'mds.sampling.freqValue', hintKey: 'mds.sampling.freqValueHint', min: 1, disabled: !needFreqValue },
      {
        kind: 'select',
        key: 'pickRule',
        labelKey: 'mds.sampling.pickRule',
        options: PICKS.map((p) => ({ value: p.value, label: t(p.labelKey) })),
      },
      { kind: 'number', key: 'pickValue', labelKey: 'mds.sampling.pickValue', hintKey: 'mds.sampling.pickValueHint', min: 1, disabled: !needPickValue },
      {
        kind: 'select',
        key: 'inspectionStdId',
        labelKey: 'mds.sampling.inspectionStd',
        allowClear: true,
        showSearch: true,
        options: stds.map((s) => ({ value: s.id, label: `${s.code} ${s.name}` })),
      },
      {
        kind: 'select',
        key: 'edcParamSetId',
        labelKey: 'mds.sampling.edcParamSet',
        allowClear: true,
        showSearch: true,
        options: paramSets.map((s) => ({ value: s.id, label: s.name ? `${s.code} ${s.name}` : s.code })),
      },
      { kind: 'switch', key: 'tightenOnFail', labelKey: 'mds.sampling.tightenOnFail' },
      { kind: 'switch', key: 'enabled', labelKey: 'mds.topo.status' },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [md.mode, needFreqValue, needPickValue, stds, paramSets],
  );

  return (
    <Page>
      <GuideBar />
      <div className="op-layout">
        <DataTable<SamplingPlan>
          titleKey="mds.sampling.listTitle"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'mds.sampling.searchPlaceholder' }}
          headActions={
            <Can perm={MDS_PERMS.samplingPlan.create}>
              <CimButton type="primary" size="small" onClick={openCreate}>
                {t('mds.common.create')}
              </CimButton>
            </Can>
          }
          actions={
            <Can perm={MDS_PERMS.samplingPlan.delete}>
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
                  <h3 className="op-detail-title">{t('mds.sampling.createTitle')}</h3>
                ) : (
                  <h3 className="op-detail-title">{md.selected!.planCode}</h3>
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
                onChange={(patch: Record<string, unknown>) => setForm((f) => ({ ...f, ...(patch as Partial<SamplingFormState>) }))}
                columns={2}
              />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
