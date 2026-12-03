import BrandIcon from '@/components/BrandIcon';
import { useTranslation } from 'react-i18next';
import { SsoCallbackPage } from '@cim/shell';
import { useAuthStore } from '@/store/authStore';

/** SSO 回跳接收：写入令牌并跳首页，逻辑与其余 ap 共用。 */
export default function SsoCallback() {
  const { t } = useTranslation();
  return (
    <SsoCallbackPage
      mark={<BrandIcon />}
      brand="CIM MES"
      label={t('login.redirecting')}
      setSession={(token, refreshToken) => useAuthStore.getState().setSession(token, refreshToken)}
    />
  );
}
