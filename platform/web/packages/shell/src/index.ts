// @cim/shell —— 控制台外壳（五个 ap 共用）。
//
// 依赖方向：`@cim/ui`（样式）→ `@cim/shell` ← 应用。外壳不依赖 @cim/data / @cim/i18n：
// 菜单是数据模型、文案是注入字符串，切换语言由应用重渲染驱动（见 types.ts 说明）。
export { ConsoleShell, type ConsoleShellProps } from './ConsoleShell';
export {
  ProtectedRoute,
  RequirePermission,
  type ProtectedRouteProps,
  type RequirePermissionProps,
} from './guards';
export { TabStrip, type TabStripProps } from './TabStrip';
export {
  SsoRelay,
  createSsoBinding,
  redirectToSso,
  resolveIamBase,
  ssoLoginUrl,
  type SsoBinding,
  type SsoBindingOptions,
  type SsoLoginUrlOptions,
  type SsoRelayProps,
} from './sso';
export { SsoLoginPage, type SsoLoginPageLabels, type SsoLoginPageProps } from './SsoLoginPage';
export { SsoCallbackPage, type SsoCallbackPageProps } from './SsoCallbackPage';
export { createTabStore, type TabItem, type TabState } from './createTabStore';
export { createAuthStore, type AuthSession, type AuthState, type CreateAuthStoreOptions, type CimMenuNode, type RawMenuNode, normalizeMenuTree } from './createAuthStore';
export {
  createMenuRoutes,
  type CreateMenuRoutesOptions,
  type MenuRoute,
  type PageRegistry,
} from './menuRoutes';
export { useShellTabs, type UseShellTabsOptions } from './useShellTabs';
export {
  buildNavGroups,
  useShellWiring,
  type NavBuildOptions,
  type ShellThemeIo,
  type ShellWiring,
  type UseShellWiringOptions,
} from './useShellWiring';
export {
  LocaleSwitcher,
  useLocaleSwitcher,
  type LocaleSwitcherProps,
  type ShellLocale,
  type ShellLocaleRuntime,
  type UseLocaleSwitcherResult,
} from './LocaleSwitcher';
export {
  NotificationBell,
  type NotificationBellLabels,
  type NotificationBellProps,
  type ShellNotifyItem,
} from './NotificationBell';
export {
  ShellNotifyBell,
  useShellNotify,
  type ShellNotifyBellLabels,
  type ShellNotifyBellProps,
  type ShellNotifyBizEvent,
  type UseShellNotifyOptions,
  type UseShellNotifyResult,
} from './ShellNotifyBell';

export {
  IconChevron,
  IconLogout,
  IconMoon,
  IconShield,
  IconSidebar,
  IconSun,
  IconX,
} from './icons';
export { mergeDomainMessages, type DomainMessages } from './domainMessages';
export { SHELL_DARK_THEMES, SHELL_THEMES } from './types';
export type {
  ShellBrand,
  ShellEnv,
  ShellIconCmp,
  ShellLabels,
  ShellNavGroup,
  ShellNavItem,
  ShellTab,
  ShellTabLabels,
  ShellTabs,
  ShellTheme,
  ShellUser,
} from './types';
