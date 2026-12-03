import { useTranslation } from 'react-i18next';
import { useAuthStore } from '@/store/authStore';
import { ShellNotifyBell } from '@cim/shell';

/**
 * 顶栏通知铃（IAM 薄接线）。
 *
 * <p>界面与 SSE 数据侧都在 `@cim/shell` 的 {@link ShellNotifyBell}，本文件只声明
 * 属于 IAM 的两件事：订阅地址 + 令牌回调（认证态 EventSource 由 SseClient 拼
 * `?token=<JWT>`，令牌在内存 store，与 lib/api.ts 的闭包取值同理不踩 TDZ）、
 * 文案键（iam.bell.*，译文在后端 ConsoleCatalog——IAM 的文案约定改库不发版）。
 * IAM 侧目前无业务推送方，铃恒为空列表；通知底座装上后，未来的推送方
 * （如密码到期提醒）无需再动前端结构。</p>
 */
export default function NotificationBell() {
  const { t } = useTranslation();

  return (
    <ShellNotifyBell
      streamUrl={() => '/api/v1/sys/notify/stream'}
      getToken={() => useAuthStore.getState().token}
      labels={{
        title: t('iam.bell.title'),
        empty: t('iam.bell.empty'),
        connectedHint: t('iam.bell.connected'),
        disconnectedHint: t('iam.bell.disconnected'),
        fallbackTitle: t('iam.bell.title'),
      }}
    />
  );
}
