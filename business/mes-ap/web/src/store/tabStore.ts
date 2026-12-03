// 页签 store：实现在 @cim/shell 的 createTabStore，本文件只声明固定签。
// 「工作台」(/) 是固定签不可关闭；标题只存 i18nCode 不存译文；不落盘。
import { createTabStore, type TabItem } from '@cim/shell';

export const HOME_PATH = '/';
export const useTabStore = createTabStore(HOME_PATH);
export type { TabItem };
