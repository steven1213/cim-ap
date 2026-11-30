/**
 * 域文案自注册约定（与后端 DomainModule SPI 同哲学：加域 = 建域文件，中央文件零改动）。
 *
 * <p><b>约定</b>：宿主 ap 建 {@code src/domains/<域>/messages.ts}，导出
 * {@code messages = { zh: Record<key, string>; en: Record<key, string> }} 三件套之一
 * （perms.ts / types.ts 同目录）；中央 {@code lib/i18n/messages.ts} 用
 * {@code import.meta.glob} 构建期收集后经 {@link mergeDomainMessages} 并入内置包：</p>
 *
 * <pre>
 *   // glob 字面量（星号与斜杠之间无转义，此处为文档示意的伪代码）
 *   const domainMessages = import.meta.glob('../../domains/&#42;/messages.ts', {
 *     eager: true,
 *     import: 'messages',
 *   }) as Record&lt;string, DomainMessages&gt;;
 *   ...
 *   export const zhCN = { ...mergeDomainMessages(domainMessages, 'zh'), 'mds.nav.x': '…', ... };
 * </pre>
 *
 * <p><b>注意</b>：{@code import.meta.glob} 是 Vite 构建期静态替换，必须以<b>字面量</b>
 * 形式出现在宿主源码里（不能封装进本包）——本包只提供合并与类型；glob 相对路径以
 * 宿主 messages.ts 所在目录为准。中英文须成对（缺对在运行期缺键上报可见）。</p>
 */
export interface DomainMessages {
  zh: Record<string, string>;
  en: Record<string, string>;
}

/** 合并全部域片段的指定语言段（后写覆盖先写——同键冲突按 glob 展开顺序，域间键以 `域.` 前缀隔离不冲突）。 */
export function mergeDomainMessages(
  frags: Record<string, DomainMessages>,
  lang: 'zh' | 'en',
): Record<string, string> {
  return Object.values(frags).reduce<Record<string, string>>(
    (acc, frag) => ({ ...acc, ...frag[lang] }),
    {},
  );
}
