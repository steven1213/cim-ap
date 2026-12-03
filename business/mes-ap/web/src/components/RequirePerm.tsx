import type { ReactNode } from 'react';
import { RequirePermission } from '@cim/shell';
import { useHasPermission } from '@/lib/usePermission';
import ForbiddenPage from '@/pages/ForbiddenPage';

/**
 * 路由级权限守卫：无所需权限就地渲染 403（URL 不变）。
 * 权威鉴权在后端，本页只是前端体验；dev 通道恒放行。
 */
export default function RequirePerm({ code, children }: { code?: string | null; children: ReactNode }) {
  const allowed = useHasPermission(code);
  return (
    <RequirePermission allowed={allowed} fallback={<ForbiddenPage />}>
      {children}
    </RequirePermission>
  );
}
