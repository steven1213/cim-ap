import { useEffect, useMemo, useState } from 'react';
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
import * as api from '@/lib/api';
import { MES_PERMS } from '@/lib/permCodes';
import { useMasterDetail } from '@/lib/useMasterDetail';
import type { OrderInboxView } from '@/types';

/**
 * ERP 集成待办（OrderInboxPage）——与 MDS 同一套「左列表 + 右详情」动线。
 *
 * <p>坏报文不丢、不无限重试、不污染领域表。修好 ERP 编码映射后点「重放」
 * 重新走翻译 + 领域服务；对象级动作贴详情头。本页只读，不改报文。</p>
 */

interface InboxFormState {
  caseNo: string;
  sourceSystem: string;
  externalOrderNo: string;
  externalLineNo: string;
  externalVersion: string;
  errorCode: string;
  errorMessage: string;
  status: string;
  rawPayload: string;
}

const EMPTY: InboxFormState = {
  caseNo: '', sourceSystem: '', externalOrderNo: '', externalLineNo: '',
  externalVersion: '', errorCode: '', errorMessage: '', status: '', rawPayload: '',
};

function formFrom(row: OrderInboxView | null): InboxFormState {
  return row ? {
    caseNo: row.caseNo,
    sourceSystem: row.sourceSystem,
    externalOrderNo: row.externalOrderNo,
    externalLineNo: row.externalLineNo,
    externalVersion: String(row.externalVersion),
    errorCode: row.errorCode ?? '',
    errorMessage: row.errorMessage ?? '',
    status: row.status,
    rawPayload: row.eventId ?? '',
  } : EMPTY;
}

function statusClass(status: string): string {
  const map: Record<string, string> = {
    PENDING: 'flow-status-pending', RESOLVED: 'flow-status-resolved', DISCARDED: 'flow-status-discarded',
  };
  return `flow-status ${map[status] ?? 'flow-status-pending'}`;
}

export default function OrderInboxPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const [form, setForm] = useState<InboxFormState>(EMPTY);
  const [actionBusy, setActionBusy] = useState(false);

  // 待办只读：无 create/edit，remove 即 discard（丢弃）。
  const md = useMasterDetail<OrderInboxView>({
    fetchList: (signal) => api.listOrderInbox({ signal }),
    remove: (id) => api.discardOrderInbox(id).then(() => undefined),
    filter: (r, kw) =>
      r.caseNo.toLowerCase().includes(kw) ||
      r.externalOrderNo.toLowerCase().includes(kw) ||
      (r.errorCode ?? '').toLowerCase().includes(kw),
    // 只读页不进编辑模式，恒不脏
  });

  // 查看态表单跟随选中行（防止切行后详情残留上一行内容）
  const selectedCaseNo = md.selected?.caseNo ?? null;
  useEffect(() => {
    setForm(formFrom(md.selected));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedCaseNo]);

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

  const columns = useMemo<Array<DataTableColumn<OrderInboxView>>>(
    () => [
      { key: 'caseNo', titleKey: 'inbox.col.case', width: 170, mono: true },
      { key: 'sourceSystem', titleKey: 'inbox.col.system', width: 100 },
      { key: 'externalOrderNo', titleKey: 'inbox.col.order', width: 150, mono: true },
      { key: 'externalVersion', titleKey: 'inbox.col.version', width: 90, align: 'right' },
      { key: 'errorCode', titleKey: 'inbox.col.error', width: 180, ellipsis: true },
      {
        key: 'status', titleKey: 'inbox.col.status', width: 110,
        render: (r) => <span className={statusClass(r.status)}>{r.status}</span>,
      },
      { key: 'retryCount', titleKey: 'inbox.col.retries', width: 90, align: 'right' },
    ],
    [t],
  );

  const fields = useMemo<Array<FormField<InboxFormState>>>(
    () => [
      { kind: 'text', key: 'caseNo', labelKey: 'inbox.col.case', mono: true, disabled: true },
      { kind: 'text', key: 'sourceSystem', labelKey: 'inbox.col.system', disabled: true },
      { kind: 'text', key: 'externalOrderNo', labelKey: 'inbox.col.order', mono: true, disabled: true },
      { kind: 'text', key: 'externalLineNo', labelKey: 'inbox.col.line', disabled: true },
      { kind: 'text', key: 'externalVersion', labelKey: 'inbox.col.version', disabled: true },
      { kind: 'text', key: 'errorCode', labelKey: 'inbox.col.error', disabled: true },
      { kind: 'textarea', key: 'errorMessage', labelKey: 'inbox.col.message', span: 2, disabled: true },
      { kind: 'text', key: 'rawPayload', labelKey: 'inbox.col.eventId', disabled: true },
    ],
    [t],
  );

  const headerActions = md.selected ? (
    <>
      <Can perm={MES_PERMS.orderInbox.resolve}>
        <CimButton type="primary" size="small" disabled={md.selected.status !== 'PENDING' || actionBusy}
          onClick={() => void act(() => api.retryOrderInbox(md.selected!.caseNo), 'inbox.action.replayed')}>
          {t('inbox.action.retry')}
        </CimButton>
      </Can>
      <Can perm={MES_PERMS.orderInbox.resolve}>
        <CimButton size="small" danger disabled={md.selected.status !== 'PENDING' || actionBusy}
          onClick={() => void md.doDelete(md.selected!)}>
          {t('inbox.action.discard')}
        </CimButton>
      </Can>
    </>
  ) : null;

  return (
    <Page>
      <div className="op-layout">
        <DataTable<OrderInboxView>
          titleKey="inbox.title"
          subKey="inbox.desc"
          columns={columns}
          rows={md.rows}
          rowKey={(r) => r.id}
          loading={md.res.loading}
          error={md.res.error?.message ?? null}
          onRetry={md.res.refresh}
          search={{ value: md.keyword, onChange: md.setKeyword, placeholderKey: 'inbox.search' }}
          onRefresh={md.res.refresh}
          selectedKeys={md.checkedKeys}
          onSelectionChange={md.setCheckedKeys}
          onRowClick={(r) => void md.onRowClick(r)}
          rowClassName={(r) => (r.id === md.selectedId ? 'row-selected' : '')}
          emptyTitleKey="common.empty"
        />

        <Panel className="op-detail">
          {!md.selected ? (
            <EmptyState titleKey="mes.common.selectHint" />
          ) : (
            <div className="op-detail-body">
              <div className="op-detail-head">
                <h3 className="op-detail-title">{md.selected.caseNo}</h3>
                <span className={statusClass(md.selected.status)}>{md.selected.status}</span>
                <div className="op-detail-actions">{headerActions}</div>
              </div>
              <FormGrid fields={fields} value={form} disabled columns={2} onChange={() => {}} />
            </div>
          )}
        </Panel>
      </div>
    </Page>
  );
}
