import { useEffect, useMemo, useRef, useState } from 'react';
import { useConfirm, useToast } from '@cim/ui';
import { useResource } from './useResource';

/** 右详情三态（复制动作由页面自持，不进本 Hook）。 */
export type DetailMode = 'view' | 'edit' | 'create';

/** 编辑锁端口——各 ap 注入自己的锁 API（包只统一语义，不统一业务端点）。 */
export interface MasterDetailLockPort {
  /** 抢锁（被占用时 reject，message 面向用户：谁正在编辑）；返回值由端口自定义。 */
  claim: (id: string) => Promise<unknown>;
  /** 释放锁（失败静默：卸载兜底场景不允许再弹错）。 */
  release: (id: string) => void;
}

/** 交互文案（页面用 t() 生成；键归各 ap 的 messages，包不内置文案）。 */
export interface MasterDetailTexts {
  discardTitle: string;
  discardText: string;
  ok: string;
  delete: string;
  confirmDelete: string;
  deleted: string;
  batchDeleteConfirm: string;
  batchDeleteConfirmText: (n: number) => string;
  batchResult: (ok: number, fail: number) => string;
}

export interface MasterDetailOptions<T extends { id: string }> {
  /** 拉取列表（keyword 由页面侧 filter 客户端过滤，或后端自行处理）。 */
  fetchList: (signal?: AbortSignal) => Promise<T[]>;
  /** 单条删除（批量删除循环复用）。 */
  remove: (id: string) => Promise<void>;
  /** 编辑锁端口；无锁域不传。编辑抢锁、取消/切换/卸载显式释放，保存由后端同事务清锁。 */
  lock?: MasterDetailLockPort;
  /** 交互文案（必传——文案归属各 ap 的 i18n）。 */
  texts: MasterDetailTexts;
  /** 客户端关键字过滤（列表 API 不支持 keyword 的域）。 */
  filter?: (row: T, keyword: string) => boolean;
  /** 页面侧脏检查（有未保存修改时切行需确认放弃）。 */
  isDirty?: () => boolean;
}

/**
 * 「左列表 + 右详情」动线 Hook——简单主数据与主从编辑页共用的状态机统一实现。
 *
 * <p>高频动线（搜索 → 点选 → 就地编辑 → 保存）全程零弹窗：编辑在右侧详情面板完成，
 * 不丢视线焦点；中频动作（新建/批量删除）在列表工具栏；对象级动作（编辑/删除）贴详情头。</p>
 *
 * <p>编辑锁「人 vs 人」互斥：进入编辑先抢锁（抢不到提示谁正在编辑，不进表单）；保存成功由
 * 后端同事务清锁，取消/切行/卸载由本 Hook 显式释放。批量删除逐条执行并汇报成败。</p>
 *
 * <p><b>脏检查口径（踩坑结晶）</b>：isDirty 由页面提供，但本 Hook 保证只在
 * {@link DetailMode} ≠ view 时询问——切行确认必须以「进入模式时的种子快照」为基准，
 * 新建态的种子行与编辑态拉回的明细都要写进页面的 initial*Ref，否则刚进模式就误弹「放弃修改」。</p>
 */
export function useMasterDetail<T extends { id: string }>(opts: MasterDetailOptions<T>) {
  const toast = useToast();
  const confirm = useConfirm();

  const [keyword, setKeyword] = useState('');
  const res = useResource(({ signal }) => opts.fetchList(signal));
  const list = useMemo(() => res.data ?? [], [res.data]);

  // 左列表：选中 + 勾选（批量删除）
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [checkedKeys, setCheckedKeys] = useState<string[]>([]);

  // 右详情：view | edit | create
  const [mode, setMode] = useState<DetailMode>('view');
  const [busy, setBusy] = useState(false);

  /** 编辑中持有锁的行 id（保存清锁在后端事务内，前端只在取消/切换/卸载时显式释放）。 */
  const lockedIdRef = useRef<string | null>(null);
  const dirtyFnRef = useRef<() => boolean>(() => false);
  dirtyFnRef.current = opts.isDirty ?? (() => false);
  const optsRef = useRef(opts);
  optsRef.current = opts;

  const releaseLock = (id: string) => {
    optsRef.current.lock?.release(id);
  };

  // 卸载兜底：编辑中直接离开页面，释放持有的编辑锁
  useEffect(
    () => () => {
      if (lockedIdRef.current) releaseLock(lockedIdRef.current);
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  );

  const rows = useMemo(() => {
    const kw = keyword.trim().toLowerCase();
    const filter = optsRef.current.filter;
    if (!kw || !filter) return list;
    return list.filter((r) => filter(r, kw));
  }, [list, keyword]);

  const selected = useMemo(() => list.find((r) => r.id === selectedId) ?? null, [list, selectedId]);

  const enterCreate = () => {
    setMode('create');
  };

  /** 进入编辑：先抢锁，抢不到提示「谁正在编辑」；返回是否成功进入。 */
  const enterEdit = async (row: T): Promise<boolean> => {
    const lock = optsRef.current.lock;
    if (lock) {
      try {
        await lock.claim(row.id);
      } catch (e) {
        toast.error(e instanceof Error ? e.message : String(e));
        return false;
      }
    }
    lockedIdRef.current = row.id;
    setMode('edit');
    return true;
  };

  /** 退出编辑回查看：显式释放编辑锁。 */
  const backToView = () => {
    if (lockedIdRef.current) {
      releaseLock(lockedIdRef.current);
      lockedIdRef.current = null;
    }
    setMode('view');
  };

  const onRowClick = async (row: T) => {
    if (row.id === selectedId && mode === 'view') return;
    if (mode !== 'view' && dirtyFnRef.current()) {
      const ok = await confirm({
        title: opts.texts.discardTitle,
        content: opts.texts.discardText,
        ok: opts.texts.ok,
      });
      if (!ok) return;
    }
    if (lockedIdRef.current) {
      releaseLock(lockedIdRef.current);
      lockedIdRef.current = null;
    }
    setSelectedId(row.id);
    setMode('view');
  };

  /** 保存成功后的统一收尾：刷新列表、选中刚保存的行、回查看态（锁已由后端同事务清掉）。 */
  const saved = (id: string) => {
    lockedIdRef.current = null;
    res.refresh();
    setSelectedId(id);
    setMode('view');
  };

  const doDelete = async (row: T) => {
    const ok = await confirm({
      title: opts.texts.delete,
      content: opts.texts.confirmDelete,
      danger: true,
      ok: opts.texts.delete,
    });
    if (!ok) return;
    try {
      await optsRef.current.remove(row.id);
      toast.success(opts.texts.deleted);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
      return;
    }
    if (row.id === selectedId) setSelectedId(null);
    setCheckedKeys((ks) => ks.filter((k) => k !== row.id));
    res.refresh();
  };

  const doBatchDelete = async () => {
    if (!checkedKeys.length) return;
    const ok = await confirm({
      title: opts.texts.batchDeleteConfirm,
      content: opts.texts.batchDeleteConfirmText(checkedKeys.length),
      ok: opts.texts.delete,
      danger: true,
    });
    if (!ok) return;
    let okCount = 0;
    let failCount = 0;
    for (const id of checkedKeys) {
      try {
        await optsRef.current.remove(id);
        okCount += 1;
      } catch {
        failCount += 1;
      }
    }
    if (failCount === 0) toast.success(opts.texts.deleted);
    else toast.error(opts.texts.batchResult(okCount, failCount));
    if (selectedId && checkedKeys.includes(selectedId)) setSelectedId(null);
    setCheckedKeys([]);
    res.refresh();
  };

  return {
    keyword,
    setKeyword,
    res,
    rows,
    selected,
    selectedId,
    checkedKeys,
    setCheckedKeys,
    mode,
    busy,
    setBusy,
    enterCreate,
    enterEdit,
    backToView,
    onRowClick,
    saved,
    doDelete,
    doBatchDelete,
  };
}
