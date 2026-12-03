import { useTranslation } from 'react-i18next';

/** 403 兜底页：路由级权限门未授权时就地渲染（URL 不变）。 */
export default function ForbiddenPage() {
  const { t } = useTranslation();
  return (
    <div className="forbidden">
      <h1>403</h1>
      <p>{t('common.forbidden')}</p>
    </div>
  );
}
