import { useTranslation } from 'react-i18next';
import { useIdentityStore } from '@/store/identityStore';
import { notificationsStreamUrl } from '@/lib/api';
import { useToast } from '@cim/ui';
import { ShellNotifyBell, type ShellNotifyBizEvent } from '@cim/shell';

/**
 * 顶栏通知铃（approval 薄接线）。
 *
 * <p>界面与 SSE 数据侧（建连 / 信封解包 / 会话内存列表 / 连接态灯）都在 `@cim/shell`
 * 的 {@link ShellNotifyBell}，本文件只保留属于 approval 的两件事：订阅地址
 * （sso 通道带 `?token=`、dev 通道带 `?userId=&tenantId=`，见 {@link notificationsStreamUrl}）
 * 与按业务类型弹 toast。本 ap 没有通知表，红点是会话内存列表（刷新即清零）。</p>
 */
export default function NotificationBell() {
  const { t } = useTranslation();
  const toast = useToast();
  const userId = useIdentityStore((s) => s.userId);

  function onEvent(biz: ShellNotifyBizEvent) {
    if (biz.type === 'NEW_TASK') {
      toast.info(`${t('bell.newTask')}: ${biz.name ?? biz.taskId ?? ''}`);
    } else if (biz.type === 'URGE') {
      toast.warning(`${t('bell.urge')}: ${biz.title ?? biz.name ?? ''}`);
    } else if (biz.type === 'TASK_OVERDUE') {
      toast.warning(`${t('bell.overdue')}: ${biz.name ?? biz.taskId ?? ''}`);
    }
  }

  return (
    <ShellNotifyBell
      streamUrl={notificationsStreamUrl}
      identity={userId}
      labels={{
        title: t('bell.title'),
        empty: t('bell.empty'),
        connectedHint: t('bell.connected'),
        disconnectedHint: t('bell.disconnected'),
        fallbackTitle: t('bell.title'),
      }}
      onEvent={onEvent}
    />
  );
}
