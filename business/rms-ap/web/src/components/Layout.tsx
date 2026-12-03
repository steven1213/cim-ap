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
 * RMS 控制台外壳——薄接线层。
 *
 * <p>外壳框架与接线逻辑来自共享包（{@link ConsoleShell} + {@link useShellWiring}，
 * 与 IAM / MDS / approval 同一份）。本文件只保留 RMS 自己的差异：菜单树来源、
 * 品牌文案、通知铃数据侧（持久表 + 轮询 + SSE）、footer 文案与登出流转。超管徽标由接线统一判定
 * （permissions 含平台通配码 SUPER_ADMIN），不再由本文件自判。通知铃与语言切换是
 * 外壳一等结构（bell / localeSwitcher props），顺序由外壳固定，不再塞 topbarExtra。</p>
 *
 * <p>侧栏数据源是<b>后端菜单树</b>（`/rms/me/menus`，authStore 启动时拉取、按角色过滤）
 * ——菜单与按钮全部在 {@code sys_menu} 里在线维护（菜单管理页 `/menus`）。三级结构：
 * 分组 DIR → 模块 DIR → 页面 MENU，由共享的 buildNavGroups 统一转换。</p>
 */
export default function Layout() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const user = useAuthStore((s) => s.user);
  const permissions = useAuthStore((s) => s.permissions);
  const menus = useAuthStore((s) => s.menus);
  const logout = useAuthStore((s) => s.logout);

  const wiring = useShellWiring({
    app: 'rms',
    labelNs: 'rms',
    menus,
    resolveIcon: (key) => resolveIcon(key),
    useTabStore,
    themeIo: { read: readTheme, persist: persistTheme, apply: applyTheme },
    permissions,
  });

  return (
    <ConsoleShell
      storageKey="rms"
      brand={{ logo: <BrandIcon />, title: 'CIM RMS', subtitle: t('rms.shell.brandSub') }}
      groups={wiring.groups}
      labels={wiring.labels}
      collapsibleGroups
      sidebarNote={t('rms.shell.crypto')}
      user={{ name: user?.username ?? t('rms.common.dash'), meta: user?.tenantId ? `tenant:${user.tenantId}` : 'local' }}
      roleBadge={wiring.roleBadge}
      env={wiring.env}
      bell={<NotificationBell />}
      localeSwitcher={<LanguageSwitcher />}
      footerApp="CIM-AP / RMS-AP"
      footerTagline={t('rms.shell.tagline')}
      theme={wiring.theme}
      onThemeChange={wiring.onThemeChange}
      onLogout={async () => {
        await logout();
        wiring.clearTabs(); // 下一个登录者不应看到上一个人的页签残留
        navigate('/login');
      }}
      tabs={wiring.tabs}
    >
      <Outlet />
    </ConsoleShell>
  );
}
