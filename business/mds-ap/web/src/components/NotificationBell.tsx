import { useTranslation } from 'react-i18next';
import { useAuthStore } from '@/store/authStore';
import { ShellNotifyBell } from '@cim/shell';

/**
 * 顶栏通知铃（MDS 薄接线）。
 *
 * <p>界面与 SSE 数据侧都在 `@cim/shell` 的 {@link ShellNotifyBell}，本文件只声明
 * 属于 MDS 的两件事：订阅地址 + 令牌回调（认证态 EventSource 由 SseClient 拼
 * `?token=<JWT>`，令牌在内存 store）。后端 cim-notify-starter 已就位
 * （主数据变更经 /sys/notify/stream 推给订阅方），红点是会话内存列表。</p>
 */
export default function NotificationBell() {
  const { t } = useTranslation();

  return (
    <ShellNotifyBell
      streamUrl={() => '/api/v1/sys/notify/stream'}
      getToken={() => useAuthStore.getState().token}
      labels={{
        title: t('mds.bell.title'),
        empty: t('mds.bell.empty'),
        connectedHint: t('mds.bell.connected'),
        disconnectedHint: t('mds.bell.disconnected'),
        fallbackTitle: t('mds.bell.title'),
      }}
    />
  );
}
