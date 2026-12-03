// 主题读写——实现已上提至 @cim/theme，本文件只绑定 MES 的存储键。
import {
  applyTheme,
  persistTheme as persist,
  readTheme as read,
  type Theme,
} from '@cim/theme';

/** 本 ap 的偏好存储键（各 ap 前缀隔离，互不串味）。 */
const KEY = 'mes-theme';

export type { Theme };
export { applyTheme };

export const readTheme = (): Theme => read(KEY);
export const persistTheme = (theme: Theme): void => persist(KEY, theme);
