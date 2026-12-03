// 认证状态（令牌 + 身份通道）。
// 两条通道由后端 GET /api/v1/mes/me 的 authEnabled 决定：
// - sso：cim.auth.enabled=true，身份取自 JWT；无令牌中继 IAM 登录；
// - dev：cim.auth.enabled=false（本地起步），无 IAM，身份由查询参数表达。
// ⚠️ 通道开关不落盘：它是后端配置的事实；落盘会让切成 auth=true 的部署继续走 dev 绕过登录。
import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import { normalizeMenuTree, type CimMenuNode } from '@cim/shell';
import * as api from '@/lib/api';
import { sso } from '@/lib/sso';
import type { MeDto } from '@/types';

export type AuthMode = 'unknown' | 'dev' | 'sso';

interface AuthState {
  token: string | null;
  refreshToken: string | null;
  mode: AuthMode;
  user: MeDto | null;
  menus: CimMenuNode[];
  menusLoaded: boolean;
  /** 启动探针：判定通道并在已登录时带回档案 + 菜单，由 main.tsx 挂载前 await。 */
  bootstrap: () => Promise<void>;
  setSession: (token: string, refreshToken: string) => void;
  loadMe: () => Promise<void>;
  loadMenus: () => Promise<void>;
  logout: () => Promise<void>;
  clear: () => void;
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set, get) => ({
      token: null,
      refreshToken: null,
      mode: 'unknown',
      user: null,
      menus: [],
      menusLoaded: false,

      bootstrap: async () => {
        try {
          const me = await api.fetchMe();
          if (me && me.authEnabled === false) {
            set({ mode: 'dev', user: null });
            await get().loadMenus().catch((err: unknown) => {
              console.warn('[auth] dev 菜单拉取失败', err);
            });
            return;
          }
          set({ mode: 'sso', user: me ?? null });
          if (!me && get().token) {
            // 落盘令牌被服务端拒绝：清掉，否则首帧凭它误放行
            get().clear();
          }
        } catch (err) {
          // 后端不可达：按「已启用认证」处理，让用户落到中继页看到明确提示
          console.error('[auth] 认证探针失败', err);
          set({ mode: 'sso' });
        }
      },

      setSession: (token, refreshToken) => set({ token, refreshToken }),

      loadMe: async () => {
        const me = await api.getMe();
        if (!me) return;
        set({ user: me, mode: 'sso' });
      },

      loadMenus: async () => {
        const raw = await api.fetchMenus();
        set({ menus: normalizeMenuTree(raw ?? []), menusLoaded: true });
      },

      logout: async () => {
        const { token, refreshToken, mode } = get();
        if (mode === 'sso') {
          const revoked = await sso.idpLogout(token, refreshToken);
          if (!revoked) {
            console.warn('[sso] IdP 登出未确认，已清本地会话；服务端令牌可能仍在有效期内');
          }
        }
        get().clear();
      },

      clear: () => set({ token: null, refreshToken: null, user: null, menus: [], menusLoaded: false }),
    }),
    {
      name: 'mes-auth',
      partialize: (s) => ({ token: s.token, refreshToken: s.refreshToken }),
    },
  ),
);
