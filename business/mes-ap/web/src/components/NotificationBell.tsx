import { useTranslation } from 'react-i18next';
import { useAuthStore } from '@/store/authStore';
import { ShellNotifyBell } from '@cim/shell';

/**
 * 顶栏通知铃（MES 薄接线）。
 *
 * <p>界面与 SSE 数据侧都在 `@cim/shell` 的 {@link ShellNotifyBell}，本文件只声明
 * 属于 MES 的两件事：双通道订阅地址（sso 通道由 SseClient 拼 `?token=<JWT>`；dev 通道
 * 认证关闭，按 `?userId=&tenantId=` 直连，与 approval 同口径）与文案键（shell.bell.*）。
 * 红点是会话内存列表（无通知表，刷新即清零）。</p>
 */
export default function NotificationBell() {
  const { t } = useTranslation();
  const mode = useAuthStore((s) => s.mode);
  const user = useAuthStore((s) => s.user);

  // dev 通道：认证关闭，SSE 按 userId/tenantId 查询参数直连（后端 dev-accept-query-identity）。
  // sso 通道：认证态由 SseClient 的 getToken 拼 ?token=<JWT>。
  const devMode = mode !== 'sso';
  const streamUrl = () => {
    if (devMode) {
      const uid = user?.userId ?? 'anonymous';
      const tid = user?.tenantId ?? 'default';
      const params = new URLSearchParams({ userId: uid, tenantId: tid });
      return `/api/v1/sys/notify/stream?${params.toString()}`;
    }
    return '/api/v1/sys/notify/stream';
  };

  return (
    <ShellNotifyBell
      streamUrl={streamUrl}
      getToken={devMode ? undefined : () => useAuthStore.getState().token}
      identity={devMode ? (user?.userId ?? 'anonymous') : undefined}
      labels={{
        title: t('shell.bell.title'),
        empty: t('shell.bell.empty'),
        connectedHint: t('shell.bell.connected'),
        disconnectedHint: t('shell.bell.disconnected'),
        fallbackTitle: t('shell.bell.title'),
      }}
    />
  );
}
