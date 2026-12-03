import BrandIcon from '@/components/BrandIcon';
import { Outlet, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { ConsoleShell, useShellWiring } from '@cim/shell';
import { resolveIcon } from '@cim/admin';
import { useAuthStore } from '@/store/authStore';
import { useTabStore } from '@/store/tabStore';
import { applyTheme, persistTheme, readTheme } from '@/lib/theme';
import LanguageSwitcher from '@/components/LanguageSwitcher';
import NotificationBell from '@/components/NotificationBell';

/**
 * MES 控制台外壳——薄接线层。
 *
 * <p>渲染形态来自共享包（ConsoleShell + useShellWiring，与 IAM/MDS/RMS/approval 同一份）；
 * 本文件只保留 MES 自己的差异：品牌、双通道登出。shell 文案键无应用前缀（shell.*），
 * 与 approval 同口径。侧栏数据源是后端菜单树（/me/menus），菜单在线维护，App.tsx 零改动。
 * 通知铃与语言切换是外壳一等结构（bell / localeSwitcher props），顺序由外壳固定。</p>
 */
export default function Layout() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const mode = useAuthStore((s) => s.mode);
  const me = useAuthStore((s) => s.user);
  const menus = useAuthStore((s) => s.menus);
  const logout = useAuthStore((s) => s.logout);
  const isDevChannel = mode === 'dev';

  const wiring = useShellWiring({
    app: 'mes',
    labelNs: '', // shell 文案键无应用前缀（shell.*），与 approval 同口径
    menus,
    resolveIcon: (key) => resolveIcon(key),
    useTabStore,
    themeIo: { read: readTheme, persist: persistTheme, apply: applyTheme },
    permissions: isDevChannel ? [] : (me?.permissions ?? []),
  });

  return (
    <ConsoleShell
      storageKey="mes"
      brand={{ logo: <BrandIcon />, title: 'CIM MES', subtitle: t('shell.brandSub') }}
      groups={wiring.groups}
      labels={wiring.labels}
      roleBadge={wiring.roleBadge}
      collapsibleGroups
      sidebarNote={t('shell.crypto')}
      env={wiring.env}
      bell={<NotificationBell />}
      localeSwitcher={<LanguageSwitcher />}
      user={
        isDevChannel
          ? null
          : { name: me?.username ?? me?.userId ?? '—', meta: `domain:${me?.tenantId || 'default'}` }
      }
      footerApp="CIM-AP / MES-AP"
      footerTagline={t('shell.tagline')}
      theme={wiring.theme}
      onThemeChange={wiring.onThemeChange}
      onLogout={async () => {
        wiring.clearTabs();
        if (isDevChannel) {
          navigate('/');
          return;
        }
        await logout();
        navigate('/login', { replace: true });
      }}
      tabs={wiring.tabs}
    >
      <Outlet />
    </ConsoleShell>
  );
}
