import BrandIcon from '@/components/BrandIcon';
import { useTranslation } from 'react-i18next';
import { SsoLoginPage } from '@cim/shell';
import { useAuthStore } from '@/store/authStore';
import { sso } from '@/lib/sso';

/** 登录入口——页面与判断全在 @cim/shell 的 SsoLoginPage，本文件只给品牌与文案。 */
export default function LoginPage() {
  const { t } = useTranslation();
  return (
    <SsoLoginPage
      mark={<BrandIcon />}
      brand="CIM MES"
      brandSub={t('shell.brandSub')}
      getToken={() => useAuthStore.getState().token}
      setSession={(token, refreshToken) => useAuthStore.getState().setSession(token, refreshToken)}
      redirect={sso.redirect}
      idpLogout={() => sso.idpLogout(null, null)}
      labels={{
        title: t('login.title'),
        redirecting: t('login.redirecting'),
        admissionDenied: t('login.admissionDenied'),
        ssoFailed: t('login.ssoFailed'),
        switchAccount: t('login.switchAccount'),
        devPreview: t('login.devPreview'),
        devApply: t('login.devApply'),
      }}
    />
  );
}
