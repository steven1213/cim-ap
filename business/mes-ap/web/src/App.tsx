import BrandIcon from '@/components/BrandIcon';
import { Suspense, useEffect, useMemo, useState, type ReactNode } from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CimButton, CimSpin } from '@cim/ui';
import { ProtectedRoute, SsoRelay, createMenuRoutes, type PageRegistry } from '@cim/shell';
import { useAuthStore } from '@/store/authStore';
import RequirePerm from '@/components/RequirePerm';
import Layout from '@/components/Layout';

// 登录/回调/403/404 保持同步加载（未登录首屏就落在这几条上）。
import LoginPage from '@/pages/LoginPage';
import SsoCallback from '@/pages/SsoCallback';
import NotFoundPage from '@/pages/NotFoundPage';

/**
 * 页面注册表：Vite 构建期静态收集 pages/ 下所有页面。
 * 新增页面 = 建一个 tsx + 后端目录种子加一行菜单，本文件零改动。
 */
const PAGES = import.meta.glob('./pages/*.tsx') as PageRegistry;

/**
 * 菜单驱动路由：后端菜单树（按角色过滤）经 createMenuRoutes 解析出 Route。
 * ⚠️ 结果必须内联展开在 <Routes> 子级——react-router 只接受 <Route>/Fragment 子节点。
 */
function useMenuRoutes(): Array<{ path: string; element: ReactNode }> {
  const menus = useAuthStore((s) => s.menus);
  return useMemo(
    () =>
      createMenuRoutes(menus, PAGES).map((r) => ({
        path: r.path,
        element: (
          <Suspense fallback={<CimSpin block height={320} />}>
            {r.menu.permCode ? (
              <RequirePerm code={r.menu.permCode}>
                <r.Component />
              </RequirePerm>
            ) : (
              <r.Component />
            )}
          </Suspense>
        ),
      })),
    [menus],
  );
}

/**
 * 启动闸门：sso 通道先拉档案 + 菜单再渲染外壳，避免「首帧权限为空误判 403」；
 * dev 通道菜单已在 bootstrap 拉取，直接放行。三类失败分开处理——
 * 把「后端没起」当准入清态会让登录页与 IAM 无限往返。
 */
function BootGate({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  const mode = useAuthStore((s) => s.mode);
  const user = useAuthStore((s) => s.user);
  const menusLoaded = useAuthStore((s) => s.menusLoaded);
  const loadMe = useAuthStore((s) => s.loadMe);
  const loadMenus = useAuthStore((s) => s.loadMenus);
  const [booted, setBooted] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [failure, setFailure] = useState<{ kind: 'admission' | 'unavailable' | 'auth'; detail: string } | null>(null);

  useEffect(() => {
    if (mode !== 'sso') {
      setBooted(true);
      return;
    }
    if (user && menusLoaded) {
      setBooted(true);
      return;
    }
    let alive = true;
    setFailure(null);
    Promise.all([loadMe(), loadMenus()])
      .then(() => {
        if (alive) setBooted(true);
      })
      .catch((err: unknown) => {
        if (!alive) return;
        const status = (err as { response?: { status?: number } })?.response?.status;
        const bizCode = (err as { code?: unknown })?.code;
        const kind: 'admission' | 'unavailable' | 'auth' =
          status === 401 ? 'auth' : status === 403 || bizCode === 1403 ? 'admission' : 'unavailable';
        console.error('[BootGate] /me 失败', { kind, status, err });
        if (kind === 'admission' || kind === 'auth') {
          useAuthStore.getState().clear();
        }
        setFailure({ kind, detail: (err as { message?: string })?.message || String(err) });
      });
    return () => {
      alive = false;
    };
  }, [mode, user, menusLoaded, attempt, loadMe, loadMenus]);

  if (failure?.kind === 'admission') return <Navigate to="/login?error=admission" replace />;
  if (failure?.kind === 'auth') return <Navigate to="/login" replace />;
  if (failure?.kind === 'unavailable') {
    return (
      <SsoRelay mark={<BrandIcon />} brand="CIM MES" label={t('common.backendDown')} hint={t('common.backendDownHint')} busy={false}>
        <CimButton block onClick={() => setAttempt((v) => v + 1)}>
          {t('common.retry')}
        </CimButton>
        <p className="sso-relay-hint">{failure.detail}</p>
      </SsoRelay>
    );
  }
  if (mode === 'sso' && !booted) {
    return <SsoRelay mark={<BrandIcon />} brand="CIM MES" label={t('common.loading')} />;
  }
  return <>{children}</>;
}

export default function App() {
  const mode = useAuthStore((s) => s.mode);
  const token = useAuthStore((s) => s.token);
  const menuRoutes = useMenuRoutes();
  // dev 通道不设登录门；sso 要求令牌。
  const authenticated = mode === 'dev' || Boolean(token);

  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/sso" element={<SsoCallback />} />
        <Route
          element={
            <BootGate>
              <ProtectedRoute authenticated={authenticated}>
                <Layout />
              </ProtectedRoute>
            </BootGate>
          }
        >
          {menuRoutes.map((r) => (
            <Route key={r.path} path={r.path} element={r.element} />
          ))}
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </BrowserRouter>
  );
}
