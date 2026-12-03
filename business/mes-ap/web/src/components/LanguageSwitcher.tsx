import { useTranslation } from 'react-i18next';
import { LocaleSwitcher, useLocaleSwitcher } from '@cim/shell';
import { changeLanguage, currentLang, loadLocales } from '@/lib/i18n';

/** 语言切换器（顶栏共用）：界面与通用逻辑在 @cim/shell，本应用只给文案。 */
export default function LanguageSwitcher({ className = '' }: { className?: string }) {
  const { t } = useTranslation();
  const { locales, lang, busy, change } = useLocaleSwitcher({
    currentLang,
    changeLanguage,
    loadLocales,
  });
  return (
    <LocaleSwitcher
      locales={locales}
      value={lang}
      onChange={change}
      busy={busy}
      className={className}
      label={t('shell.language')}
    />
  );
}
