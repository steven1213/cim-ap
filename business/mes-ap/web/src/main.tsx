import ReactDOM from 'react-dom/client';
import { useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import App from './App';
import {
  CimProvider,
  UiLocaleProvider,
  UiPermissionProvider,
  UiToastProvider,
  configurePagination,
} from '@cim/ui';
import { hasPerm, usePermissions } from '@/lib/usePermission';
import { useAuthStore } from '@/store/authStore';
import { bootstrapI18n } from '@/lib/i18n';
import '@cim/ui/index.css';
import './styles.css';

// 全局分页默认：每页 10/30/50，默认 30。
configurePagination({ sizeOptions: [10, 30, 50], defaultSize: 30 });

/**
 * 平台组件文案由应用注入（@cim/ui 本身不依赖 i18n）；locale 变化时重渲染。
 *
 * UiToastProvider 必须在 CimProvider 内（message/modal 要读 ConfigProvider 主题）；
 * UiPermissionProvider 在 CimProvider 外侧（只做权限判定注入，不挂则权限门静默失效）。
 */
function Root() {
  const { t, i18n } = useTranslation();
  const uiT = useCallback((key: string, vars?: Record<string, unknown>) => String(t(key, vars)), [t]);
  // 「键是否存在」交给 i18n 判断，各组件的内置兜底只在真缺键时生效
  const uiHas = useCallback((key: string) => i18n.exists(key), [i18n]);
  const perms = usePermissions();
  const permsReady = useAuthStore((s) => s.menusLoaded);
  // dev 通道无 IAM 身份、权限集为空：必须走 hasPerm 的恒放行分支，
  // 否则 <Can> 在 ready 后把全部按钮藏掉（本机起步一片空白）。
  const uiHasPerm = useCallback((code: string) => hasPerm(code), [perms]);

  return (
    <UiLocaleProvider t={uiT} locale={i18n.language} hasKey={uiHas}>
      <UiPermissionProvider has={uiHasPerm} ready={permsReady}>
        <CimProvider>
          <UiToastProvider>
            <App />
          </UiToastProvider>
        </CimProvider>
      </UiPermissionProvider>
    </UiLocaleProvider>
  );
}

// 先灌译文，再探明认证通道（ProtectedRoute 首帧就要知道该不该放行），最后挂载。
// 不用 React.StrictMode：dev 下挂载→卸载→再挂载会让 useEffect 数据加载执行两次。
bootstrapI18n().then(async () => {
  await useAuthStore.getState().bootstrap();
  ReactDOM.createRoot(document.getElementById('root')!).render(<Root />);
});
