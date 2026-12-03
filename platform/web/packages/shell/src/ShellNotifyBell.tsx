// 会话级通知数据侧 + 顶栏通知铃的「默认装配」。
//
// <p><b>为什么在 shell</b>：顶栏统一后通知铃是五个 ap 的公共结构（见 ConsoleShell 注释），
// 但各 ap 的通知基础设施不同——RMS 有持久表（`rms_notification` + 轮询 + 标记已读），
// 其余 ap 只有 cim-notify-starter 的 SSE 流（消息即焚，刷新即清零）。把「SSE 建连、
// 信封解包、会话内存列表、连接态灯」这份共性收进 shell，无表 ap 的 Layout 就只剩
// 一行 `bell={<ShellNotifyBell …/>}`；RMS 的持久表数据侧继续用裸 {@link NotificationBell}。</p>
//
// <p><b>SSE 信封</b>（与 cim-notify-starter 对齐）：`data` 为
// `{id, ts, appCode, type, payload}`，其中 `payload` 是业务 JSON 的字符串（双编码）。
// 解包失败或无 `type` 的事件直接丢弃——心跳/非业务帧不该进列表。</p>

import { useEffect, useRef, useState } from 'react';
import { SseClient } from '@cim/notify-client';
import {
  NotificationBell,
  type NotificationBellLabels,
  type ShellNotifyItem,
} from './NotificationBell';

/** 业务事件（`payload` 解包后的最小公共集；各 ap 的专有字段原样保留）。 */
export interface ShellNotifyBizEvent {
  type?: string;
  name?: string;
  title?: string;
  taskId?: string;
  [key: string]: unknown;
}

/** SSE 推送信封（payload 为业务 JSON 字符串，双编码）。 */
interface NotifyEnvelope {
  id?: string;
  ts?: number;
  appCode?: string;
  type?: string;
  payload?: string | ShellNotifyBizEvent;
}

export interface UseShellNotifyOptions {
  /** SSE 订阅地址（鉴权参数由 ap 拼好：sso 带 `?token=`，dev 带 `?userId=&tenantId=`）。 */
  streamUrl: () => string;
  /**
   * 取令牌（内存态）。给了就由 SseClient 在建连时拼 `?token=<JWT>`（EventSource 模式）
   * ——认证开启、令牌随登录刷新的 ap 用这个，而不是把令牌烙进 streamUrl。
   */
  getToken?: () => string | null | undefined;
  /** 身份键（userId 等）：变化即断开重连（approval dev 态身份切换）。 */
  identity?: string | number;
  /** 会话内最多保留条目数（默认 20，新的在前）。 */
  maxItems?: number;
  /**
   * 收到业务事件的回调（ap 弹 toast / 过滤类型用）。
   * 返回 `false` 表示该事件不入列表（比如 ap 认为不值得展示）。
   */
  onEvent?: (ev: ShellNotifyBizEvent) => void | false;
}

export interface UseShellNotifyResult {
  /** 会话内事件（新的在前）。 */
  items: ShellNotifyBizEvent[];
  /** SSE 连接态（LED 用）。 */
  connected: boolean;
}

/**
 * 会话级通知数据侧：建连 → 解包 → 内存列表。
 *
 * <p>红点语义：会话内每条都算「未到达过的消息」，`unread = items.length`，
 * 条目一律 `read: true`（没有通知表可写，也就没有已读态可言——刷新即清零）。
 * effect 只依赖 `identity`：`streamUrl`/`onEvent` 经 ref 跟进最新引用，
 * 避免「回调每次 render 都是新函数 → 反复断开重连」的自激。</p>
 */
export function useShellNotify(opts: UseShellNotifyOptions): UseShellNotifyResult {
  const [items, setItems] = useState<ShellNotifyBizEvent[]>([]);
  const [connected, setConnected] = useState(false);

  const onEventRef = useRef(opts.onEvent);
  onEventRef.current = opts.onEvent;
  const streamUrlRef = useRef(opts.streamUrl);
  streamUrlRef.current = opts.streamUrl;
  const getTokenRef = useRef(opts.getToken);
  getTokenRef.current = opts.getToken;
  const maxRef = useRef(opts.maxItems ?? 20);
  maxRef.current = opts.maxItems ?? 20;

  useEffect(() => {
    const client = new SseClient({
      url: streamUrlRef.current(),
      getToken: () => getTokenRef.current?.() ?? null,
      mode: 'event-source',
      onOpen: () => setConnected(true),
      onError: () => setConnected(false),
      onMessage: (m) => {
        try {
          const env = (m.data ?? {}) as NotifyEnvelope;
          const biz = (
            typeof env.payload === 'string' ? JSON.parse(env.payload) : (env.payload ?? env)
          ) as ShellNotifyBizEvent;
          if (!biz || !biz.type) return;
          if (onEventRef.current?.(biz) === false) return;
          setItems((prev) => [biz, ...prev].slice(0, maxRef.current));
        } catch {
          /* 非业务帧（心跳注释等）不进列表 */
        }
      },
    });
    client.connect();
    return () => {
      client.close();
      setConnected(false);
    };
    // 仅挂载与身份变化时建连；动态参数走 ref（见上）
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [opts.identity]);

  return { items, connected };
}

/** 通知铃文案（平台通用键 + 会话级列表专有的三条提示）。 */
export interface ShellNotifyBellLabels extends NotificationBellLabels {
  /** 连接态灯：已连接的悬停说明。 */
  connectedHint?: string;
  /** 连接态灯：已断开的悬停说明。 */
  disconnectedHint?: string;
  /** 事件缺 name/title 时的兜底标题。 */
  fallbackTitle?: string;
}

export interface ShellNotifyBellProps {
  /** SSE 订阅地址（每次建连时取值）。 */
  streamUrl: () => string;
  /** 取令牌（内存态）：给了就由 SseClient 建连时拼 `?token=<JWT>`。 */
  getToken?: () => string | null | undefined;
  /** 身份键：变化即重连。 */
  identity?: string | number;
  labels: ShellNotifyBellLabels;
  /** 会话内最多保留条目数（默认 20）。 */
  maxItems?: number;
  /** 业务事件回调（toast / 过滤）。 */
  onEvent?: (ev: ShellNotifyBizEvent) => void | false;
}

/**
 * 会话级通知铃（`NotificationBell` 的默认数据装配）。
 *
 * <p>无通知表 ap（mds/iam/mes/approval）的顶栏铃都用它：传订阅地址 + 文案即成。
 * 事件展示标题取 `name ?? title ?? fallbackTitle`，摘要取 `taskId`。</p>
 */
export function ShellNotifyBell({
  streamUrl,
  getToken,
  identity,
  labels,
  maxItems,
  onEvent,
}: ShellNotifyBellProps) {
  const { items, connected } = useShellNotify({ streamUrl, getToken, identity, maxItems, onEvent });

  const bellItems: ShellNotifyItem[] = items.map((it, i) => ({
    id: `${it.type ?? 'N'}-${it.taskId ?? ''}-${i}`,
    title: it.name ?? it.title ?? labels.fallbackTitle ?? labels.title,
    content: typeof it.taskId === 'string' ? it.taskId : null,
    read: true,
  }));

  return (
    <NotificationBell
      unread={bellItems.length}
      items={bellItems}
      labels={labels}
      connected={connected}
      connectedTitle={connected ? labels.connectedHint : labels.disconnectedHint}
    />
  );
}
