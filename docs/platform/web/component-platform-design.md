# 前端组件中台设计（多 ap 共享组件 · 主题 · 数据 · 翻译）

> 状态：**P0–P20 落地（2026-11-11）**。实现细节与实测数据见 [§10](#10-落地批次与验收标准)：P0 主题/样式、P1 组件层、P2 消息层与拆包、P3 外壳层（`@cim/shell`）、P4 数据层（`@cim/data`）+ 首批页面迁移、P5 文案层（`@cim/i18n`）+ 三应用适配层收薄、P6 第二批页面迁移（RMS 4 页 + 1 个共享弹窗）、P7 主数据三页 + 区域页对齐（RMS 4 页，含一处服务端查询修正）、P8 中页三张（+ 台组件三个缺口）、P9 特型两页、P10 配方库 + 详情抽屉、P11 签核页、P12 集成页 + 批量弹窗、P13 两个页面级取数组件、P14–P16a IAM 十三页（含 `signal` 透传、`CimInput.autoComplete`、手写树 → `CimTree`）、P16b–P16d IAM 其余三页（菜单 / 角色 / 多语言，含台组件 `components.css` 一处开关宽度修正）。P17–P20 approval 九页 + 三个共享弹窗（含 `signal` 透传、全量取回 + 本地分页、`Promise.allSettled` 合成多路、弹窗取数失败不再关窗）。**RMS 页面 19/19 迁移完毕**（余 4 页为登录/错误页，无列表无表单），页面级取数组件 5/5；**IAM 16/16 迁移完毕**；**approval 9/9 + 3 弹窗迁移完毕**——三个应用全部收敛到 `@cim/*`。
> 采用度审计：[`component-adoption-audit.md`](./component-adoption-audit.md)（2026-11-12）——页面到底有没有用组件、还有哪些该上提，含实测数字与待办清单。
> 关系：[`README.md`](./README.md) 是**单应用**的前端基础框架设计（请求层/认证/权限/状态/i18n/主题的分章详述），本文是**多 ap 共享**视角的组件中台设计，两者不冲突：README 讲「一个应用内部怎么搭」，本文讲「五个应用的公共部分怎么抽、怎么发、怎么用」。
> 冲突时以本文为准的情形：包边界、依赖方向、跨应用契约。README 的 §1–§13 仍是请求层/i18n/权限的**实现细节权威源**。

## 目录

- [1. 为什么现在做（实测数据）](#1-为什么现在做实测数据)
- [2. 三条设计铁律](#2-三条设计铁律)
- [3. 包结构与依赖方向](#3-包结构与依赖方向)
- [4. @cim/theme：主题不是皮肤](#4-cimtheme主题不是皮肤)
- [5. @cim/data：数据加载的唯一入口](#5-cimdata数据加载的唯一入口)
- [6. @cim/i18n：文案、字典、缺键](#6-cimi18n文案字典缺键)
- [7. @cim/ui：组件清单与分批](#7-cimui组件清单与分批)
- [8. @cim/shell：外壳是最后一个](#8-cimshell外壳是最后一个)
- [9. 工程化：workspaces 源码直引](#9-工程化workspaces-源码直引)
- [10. 落地批次与验收标准](#10-落地批次与验收标准)
- [11. 非目标](#11-非目标)
- [12. 待定项](#12-待定项)

---

## 1. 为什么现在做（实测数据）

| 症状 | 实测 | 代价 |
| --- | --- | --- |
| 平台前端是空壳 | `platform/web` 仅 102 行，`package.json` 选了 antd 5.21 + rhf + zod，业务侧 **0 处使用** antd | 两套技术栈并存，视觉无法统一 |
| 三个应用各自为政 | iam / rms / approval 共 38.8k 行 | 同一需求做三遍 |
| 5 个文件逐字节相同 | `format.ts`、`theme.ts`、`usePermission.ts`、`Perms.tsx`、`ProtectedRoute.tsx`（md5 一致） | 改一次要改三处，漏一处即漂移 |
| 4 个文件已开始分叉 | `Icons.tsx` 348/375/235、`TabBar` 296/295/257、`Panel`、`LanguageSwitcher`；**`Layout` 已分叉为 288/178/156** | 无人拥有的代码必然漂移 |
| i18n 三套实现 | IAM 后端驱动 230 行（四级兜底+缺键上报+整包缓存）；RMS 本地包 126 行；approval 73 行 | 同一概念三种行为，切语言表现不一致 |
| 请求层靠拷贝 | rms `api.ts` 由 IAM 拷来，注释仍写 `/api/v1/admin/users` | 契约变更时无人知会 |
| 无数据加载抽象 | 各页手写 `const [loading] = useState(false)`，34+ 处 | 无竞态防护、无去重、无轮询 |
| 语义色散落 | 三个 `styles.css` 共 221 处硬编码 hex | 同一个「设备停机」三种绿，属**认知债** |

结论：缺的不是「再写一套组件」，而是**一份让五个系统都能挂上去的接口规范**。

---

## 2. 三条设计铁律

### 2.1 组件不碰数据，也不碰文案

五个 ap 的后端契约完全不同（RMS 配方、MES 工单、MDS 设备、approval 审批单）。组件一旦内置 `fetch` 或 `t()`，就绑定死其中一家的接口与文案键空间。

**正确形态**：组件只接收 `rows / columns / loading / error`；数据由 hook 在外层灌入，文案靠 **key** 注入。

```tsx
const { rows, loading, error, refresh, lastUpdated } = useResource(
  ({ signal }) => rmsApi.listRecipes({ page, size, keyword }, signal),
  { deps: [page, size, keyword], refetchInterval: 15_000 },
);

<DataTable
  columns={[
    { key: 'code',  titleKey: 'rms.recipe.code',  width: 160 },
    { key: 'state', titleKey: 'rms.recipe.state',
      render: (r) => <EnumTag dict="recipeState" value={r.state} /> },
  ]}
  rows={rows} loading={loading} error={error} onRefresh={refresh}
/>
```

**为什么 `titleKey` 而不是 `title: t('...')`**：`t()` 在 `columns` 构造时求值，结果被数组持有；切换语言时表头不会重算。这是本设计里最容易踩的坑，必须由类型系统挡住（`titleKey: string`，禁止 `title: ReactNode` 走文案）。

**反例（禁止）**：

```tsx
// ❌ 组件内部请求：把后端契约焊进平台包
<RecipeTable toolId={id} />          // 内部 await rmsApi.list(...)
// ❌ 组件内部翻译：绑死键空间
<DataTable columns={[{ title: t('rms.recipe.code') }]} />
```

### 2.2 主题是 tokens，不是皮肤

产线场景要求**同一套组件在三种场合成立**：

| 场合 | 字号 | 点击区 | 输入设备 |
| --- | --- | --- | --- |
| 办公室后台 | 13px | ≥28px | 鼠标 |
| 洁净室触屏终端 | ≥16px | **≥40px** | 手套触控 |
| 车间常驻大屏 | ≥18px，高对比 | 只读为主 | 无 |

因此必须支持 `data-cim-density="compact | normal | touch"` + 明暗 + 高对比。**组件内禁止出现裸色值/裸 px**，全部走 `var(--cim-*)`。

### 2.3 语义状态色属平台，不属业务

设备 `UP/DOWN/PM/HOLD/ENG`、配方 `DRAFT/PENDING_SIGN/ACTIVE/OBSOLETE`、批次 `WAIT/RUN/HOLD/SCRAP`、告警三级——这些是全厂公共语言。各 ap 自定色，等于同一状态换个页面就换个含义。

**取色必须按语义，不按颜色名**：

```tsx
// ❌ 按颜色取：RUN 用绿、ACTIVE 用绿，但 RUN 是"进行中"、ACTIVE 是"已生效"
<span style={{ color: 'green' }}>
// ✅ 按语义取
<EnumTag dict="batchState" value="RUN" />   // → --cim-status-run，蓝色，非绿
```

语义档只有 5 个：`ok` / `warn` / `err` / `run`（进行中）/ `idle`（停用/历史）。每域一张映射表，表在 `@cim/theme` 里，不在业务代码里。

---

## 3. 包结构与依赖方向

```
@cim/theme   ← 无依赖，纯 CSS 变量 + 状态映射表
@cim/ui      ← 依赖 theme + antd(peer)（严禁依赖 data / i18n）
@cim/data    ← 只依赖 react（useResource / useDebounced / ApiError）
@cim/i18n    ← 只依赖 i18next + react-i18next(peer)（文案运行时：缓存 / 兜底 / 缺键 / 切语言）
@cim/shell   ← 依赖 theme + ui + react-router-dom(peer) + zustand(peer)
```

> **落地进度**：P0 建了 `@cim/theme` 与 `@cim/ui`（样式）；P1 落地组件层；P2 消息层 + 虚拟滚动 + 路由拆包；**P3 建了 `@cim/shell`**（`ConsoleShell` / `TabStrip` / `createTabStore` / `useShellTabs`），三个应用的外壳改为薄适配层，`shell.css` 仍留在 `@cim/ui`（样式与组件同源，见 §10.1 偏差表）；**P4 建了 `@cim/data`**（`useResource` / `useDebounced` / `ApiError`，见 §10.6），RMS 首批 3 页迁到组件层；**P5 建了 `@cim/i18n`**（`createI18n`，见 §10.7），三应用 `lib/i18n.ts` 从 230/127/73 行收成 63/34/29 行的声明式适配。
>
> `@cim/i18n` 的依赖也被实测推翻了一版：原设计写「依赖 `@cim/data`（拉译文/字典）+ `theme`（EnumTag 用色）」，但字典 `useDict` / `EnumTag` 最终落在 `@cim/ui`（它要按主题上色），文案运行时只需要 i18next 本身 → 现在 `@cim/i18n` 谁都不依赖，与 `@cim/ui` 平级、互不知情。
>
> `@cim/data` **不含 HTTP 传输层**：原设计写的「依赖 axios + zustand（读 token）」没有落地，因为 RMS/IAM 的 `lib/api.ts` 逐行相同、approval 的契约却不同（裸数据 + 操作人放 body），合并要么逼 approval 改契约、要么让公共层长开关。现状是各 ap 的请求层各自保留（见 §11 非目标、§12-2），`@cim/data` 只提供与传输无关的取数原语。

**依赖规则（CI 可校验）**：

| 规则 | 理由 |
| --- | --- |
| `ui` 不得 import `data` / `i18n` | 组件保持纯展示，否则又回到「组件内置请求」 |
| `ui` 可依赖 antd，**业务代码不得直接 import antd** | antd 是组件的内部实现细节：换掉它只需改 `@cim/ui`，页面不动 |
| `theme` 不得 import 任何包 | tokens 是最底层，反向依赖会造成循环 |
| `data` / `i18n` 不得 import `ui` | 数据/翻译层不应感知组件 |
| `i18n` 不横向依赖 `data` / `theme` | 文案运行时只认 i18next。组件里的文案靠反向注入（应用把 `t` 交给 `@cim/ui` 的 `UiLocaleProvider`，见 §10.6 缺陷 1），而不是 i18n 去 import 组件库 |
| `shell` 只依赖 `ui` + `theme`，**不依赖 data / i18n** | 外壳的菜单是数据模型、文案是注入字符串（见 §8），不需要请求层与翻译层 |
| `shell` **不 re-export `@cim/ui`** | 原计划「业务只 import shell」已放弃：re-export 会让「只要外壳」的入口被迫静态加载全部组件（含 antd）。现在两个入口各司其职：结构用 `@cim/shell`，控件用 `@cim/ui` |
| 业务 ap 不 import `TabStrip` 之外的外壳内部文件 | 单点入口，避免绕过 `ConsoleShell` 自己拼 DOM 造成二次分叉 |

---

## 4. @cim/theme：主题不是皮肤

### 4.1 Token 分层

| 层 | 变量族 | 示例 |
| --- | --- | --- |
| 原语 | `--cim-gray-{50..900}`、`--cim-blue-{...}` | 不直接被业务使用 |
| 语义 | `--cim-bg-{page,surface,raised}`、`--cim-text-{primary,secondary,tertiary}`、`--cim-border-*`、`--cim-primary` | 组件只用这一层 |
| 尺寸 | `--cim-space-{1..8}`、`--cim-radius-*`、`--cim-font-*`、`--cim-row-h` | 密度档改这组 |
| 状态 | `--cim-status-{ok,warn,err,run,idle}` + `-bg` 浅底 | 由 §2.3 映射表消费 |

### 4.2 密度档切换

```css
:root                        { --cim-font-base: 13px; --cim-row-h: 32px; --cim-hit: 28px; }
[data-cim-density="compact"] { --cim-font-base: 12px; --cim-row-h: 28px; --cim-hit: 24px; }
[data-cim-density="touch"]   { --cim-font-base: 16px; --cim-row-h: 52px; --cim-hit: 40px; }
[data-cim-theme="dark"]      { --cim-bg-page: #0d1117; --cim-text-primary: #e6edf3; /* … */ }
```

切换是**运行时**的（改 `<html>` 上的属性 + 落 localStorage），不重新构建。密度档与语言一样属「非敏感偏好」，可持久化；令牌不可持久化（README §5）。

### 4.3 反例

```tsx
// ❌ 硬编码
<div style={{ padding: 12, color: '#1f2329' }}>
// ✅
<div className="cim-card">   /* 内部用 var(--cim-space-3) / var(--cim-text-primary) */
```

> 门禁：Stylelint 禁止 `.css` 内出现 `#hex`/`rgb()`（`@cim/theme` 自身除外）；ESLint 禁止 JSX `style` 里的颜色/尺寸字面量。

---

## 5. @cim/data：数据加载的唯一入口

### 5.1 两个实例（沿用既成事实）

| 实例 | baseURL | 用途 |
| --- | --- | --- |
| `api` | `/api/v1` | 本 ap 自身管理面 |
| `rootApi` | `''` | 平台端点 `/sys/**`（含字典）、`/api/i18n/**` |

两个实例共用拦截器：附 `Bearer`、附 `Accept-Language`、解包 `Result<T>`（`code !== 0` 抛带 `code/errors` 的 Error）、401 清态跳登录。

> ⚠️ 踩坑记录：axios 的 `buildFullPath` 只在 url 为**绝对 URL**（带 scheme）时才跳过 baseURL 拼接，光写 `/sys/x` 仍会被拼成 `/api/v1/sys/x`——所以必须用独立实例，不能靠改调用写法。

### 5.2 `useResource` 语义（2026-11-11 已落地，见 §10.6）

```ts
function useResource<T>(
  fetcher: (ctx: { signal: AbortSignal }) => Promise<T>,
  opts?: {
    deps?: unknown[];              // 依赖变化即重取
    refetchInterval?: number;      // 毫秒；页面 hidden 时暂停，可见即补一次
    keepPreviousData?: boolean;    // 翻页时保留旧数据，避免表格闪空
    enabled?: boolean;             // 条件取数（如抽屉未打开不取）
  },
): { data?: T; loading: boolean; error?: ApiError; refresh(): void; lastUpdated?: number };
```

必须内建的 5 件事（现在各页手写 `useState` 全都缺）：

1. **竞态**：请求序号递增，只接受最新一次的回包（快速切页/切筛选时不串数据）
2. **去重**：相同 `deps + url` 的在途请求只发一次
3. **取消**：`deps` 变化/卸载时 `AbortController.abort()`，并忽略 `AbortError`
4. **轮询**：`document.hidden` 时暂停，恢复可见立即补一次（产线大屏常年开着，不能空转）
5. **不吞错**：`error` 交给页面决定是整页空态还是行内提示，不在 hook 里弹 Toast

### 5.3 分页契约

后端统一 `PageQuery` + `Page<T>`（`content / total / page / size`），前端不自己算 total，也不在前端做跨页过滤——**过滤与排序一律下推到服务端**。千行以上列表由 `DataTable` 虚拟滚动承载，不接受「一次拉全量再前端筛」。

---

## 6. @cim/i18n：文案、字典、缺键

### 6.1 三件不同的事，不要混

| 事项 | 例子 | 来源 | 变化频率 |
| --- | --- | --- | --- |
| UI 文案 | `rms.recipe.code` → 配方编码 | `cim-i18n` 后端包（`GET /api/i18n/messages`） | 运营可改，免发版 |
| 枚举字典 | `recipeState=DRAFT` → 草稿 | `sys_dict`（`GET /sys/dicts/code/{code}/items`，字段 `itemKey/itemValue`） | 主数据，需审计 |
| 缺键 | 四级兜底全未命中 | 上报 `POST /api/i18n/missing` | 生成待翻译工单 |

**关键区分**：UI 文案走 i18n，**枚举值不走 i18n**。把 `DRAFT → 草稿` 塞进 i18n 包会导致：新增枚举值要发翻译包、字典的启用/停用无法表达、后端枚举与前端键无法校验。字典的 `itemValue` 已经是当前语言的展示值，前端只负责按 `itemKey` 匹配 + 长文本截断。

### 6.2 运行时：`@cim/i18n`（2026-11-11 已落地，见 §10.7）

改造前三个应用各有一份 `lib/i18n.ts`（IAM 230 行 / RMS 127 行 / approval 73 行），其中约三分之二是同一段骨架——初始化选项、整包缓存、`humanize`、`bootstrap`、`changeLanguage`；**真正的差异只有一处：译文从哪来**（IAM 后端拉取，另两个是内置包）。

骨架收进 `createI18n(options)` 后，应用只剩声明：

```ts
const cim = createI18n({
  app: 'iam',                                           // localStorage 前缀，各 ap 必须唯一
  builtin: { 'zh-CN': zhCN, 'en-US': enUS },            // 内置包；可留空（IAM 即留空）
  remote: { loadBundle, loadLocales, reportMissing },   // 有后端 i18n 库就给，没有就不给
  onLanguageChange: setAcceptLanguage,                  // 本包不认识 axios
});
```

| 选项 | 作用 | 缺省 |
| --- | --- | --- |
| `app` | `{app}-lang` / `{app}-i18n-bundle:{lang}` 的命名空间。**必须各 ap 唯一**——同一域名不同 path 部署时，共用前缀会让 A 应用的语言偏好串到 B | 必填 |
| `builtin` | 内置包；同时是「远端只回覆盖项」时的基线。远端包**逐键覆盖**、不抹掉内置包 | `{}` |
| `remote.loadBundle` | 拉整包，返回 `{version,lang,messages}`；抛错则退回本地缓存 | 不给 = 纯内置包应用 |
| `remote.loadLocales` | 语言目录；抛错或空则回退 `locales` | 可选 |
| `remote.reportMissing` | 缺键上报；**不给只是没有工单通道**，开发态提示照旧 | 可选 |
| `onLanguageChange` | 切语言时同步 `Accept-Language` 等应用侧副作用 | 可选 |
| `missingDebounceMs` | 上报去抖窗口 | `3000` |

**四级兜底**（顺序即优先级）：目标语言（远端叠在内置包之上）→ `defaultLng` → 内置包 → 最后一级兜底。最后一级**分环境**：

- 生产：`humanize(key)`——「取末段 + 驼峰拆词 + 首字母大写」，`rms.shell.toggleTheme` → `Toggle Theme`；
- 开发：`markMissingKey(key)`——`⟦rms.shell.toggleTheme⟧`，原样暴露 key。

> 为什么不统一成一种：humanize 的产物**看起来像译文**。`rms.notFound.desc` 会显示成一个孤零零的 `Desc`，
> `cb.event.callback_failed` 变成 `Callback failed`——开发时反而看不出来（这正是 §10.6 那次中英混排的成因）。
> 生产又不能让终端用户看方括号。两个环境要的东西不一样，只能分开，而不是取折中。

> ⚠️ 本地必须缓存**整包**而非仅版本号：端点约定「版本一致则只回版本、消息体为空」，只存版本号会在刷新后拿到空包导致界面全空。

**从 IAM 原实现上提时改掉的两个缺陷**（都是「读代码看不出来，跑起来才看见」的那类）：

1. **缓存写的是远端增量，不是合并后的整包。** 原实现 `writeCachedBundle(lang, messages)` 直接把手头这段落盘。纯远端应用（IAM 无内置包、服务端又把中文并进了目标包）看不出问题；但一旦内置包与远端并存（本包支持，也是 RMS/approval 的演进方向），下次启动就会丢掉「只在内置包/上一版缓存里的键」，表现为**升级后一批文案突然退回 humanize**。改为写 `i18next.getResourceBundle()` 的合并结果。
2. **版本号乱带，一次性把整站打成 key。** 服务端 `I18nCache.version()` 是**整表快照算一个号**、与语言无关；前端原来只要本地有版本号就带上。于是「首次切到一个从没加载过的语言」→ 服务端判定「版本一致」→ 回空包 → 该语言一个键都没有。现在**只有该语言的整包已在本地时才带 `v`**。这条在应用级探针里是可见的（`log.enNoVersion`：切 en-US 的请求不带 `v`，回包才是全量）。

> ⚠️ **上面第 2 条的修法自己又开了一格，2026-11-12 补**：规则变成「本地有整包才带 `v`」之后，就出现了
> 「整包在 `localStorage`、内存里没有」这个状态——刷新页面后必然如此（`bootstrap` 只灌当前语言）。
> 此时切到该语言：带 `v` → 服务端回 `messages: {}` → `applyBundle` 视为无事发生（空包不覆盖）
> → `i18next.changeLanguage(lang)` 切到一个**一条资源都没有的语言** → 逐键回落 `fallbackLng`。
> 界面表现为「下拉已经显示 English，正文还是中文」，**不报错、不触发缺键上报**（键是命中的，
> 命中的是兜底语言的值）。所以症状是「第一次切英文生效，刷新之后怎么切都没反应」。
> 两处补：① `pullRemote` 在「回空包 + 本地有整包」时用缓存回填内存；
> ② `changeLanguage` 收尾在 dev 态检查 `hasResourceBundle`，没有就 `console.warn`——这类
> 「切了没反应」的形态只有这一个信号可留。

**三应用现状**（差异全部落在配置里，代码同构）：

| 应用 | 译文来源 | 语言目录 | 缺键上报 | 适配层 |
| --- | --- | --- | --- | --- |
| IAM | 后端 `GET /api/i18n/messages`（无内置包） | `GET /api/i18n/locales`，回退内置两种 | `POST /api/i18n/missing`，3s 攒批 | 63 行 |
| RMS | 内置包 `lib/i18n/messages.ts`（1698 行） | 内置两种 | 无（`dev` 下打控制台） | 34 行 |
| approval | 内置包（876 行） | 内置两种 | 无 | 29 行 |

> **RMS / approval 为什么还没切后端驱动**：RMS 服务端已引 `cim-i18n-starter`（`sys_i18n` 表随 V2000 建好、端点也在），但**库里没有本 ap 的译文行**——真切过去只会拿到平台内置键，1698 行译文全丢。缺的是「把译文灌进 `sys_i18n`」这一步数据动作，不是组件能力；approval 服务端则还没引 starter。两者的适配层已预留 `remote`，种子上库后各加三行即可切换，内置包永远兜底。

### 6.3 键命名规范

`{ap}.{模块}.{对象}.{语义}`，全小写点分。豁免：平台通用词用 `common.*`，平台自身用 `sys.*`。

| 反例 | 问题 |
| --- | --- |
| `配方编码` 当 key | 改文案即改 key，译文全丢 |
| `rms.Recipe.Code` | 大小写混用，DB 主键大小写敏感 |
| `rms.recipe.code.label.for.table` | 语义堆叠，复用无望 |

### 6.4 缺键怎么被发现（2026-11-12 补齐）

缺键有**三种**形态，信号强度完全不同。第一种能靠运行时发现，后两种在运行时「键是命中的」，
只能靠静态对表（源码层）或覆盖率视图（数据层）：

| 形态 | 界面表现 | 信号 |
| --- | --- | --- |
| 键在所有语言里都不存在 | 生产 humanize 假译文 / 开发 `⟦key⟧` | `missingKeyHandler`（dev 打 console，IAM 另上报） |
| 键只在默认语言里有（英文缺译） | 英文界面显示中文 | **无**：键是「命中」的（`fallbackLng` 兜住了），i18next 不会报缺键 |
| 服务端把中文并进了英文包（IAM） | 同英文界面显示中文 | **永远无**：`frontendBundle` 先放 fallback 再放 target |

**① 运行时（已改）**：`missingKeyHandler` **无条件注册**，不再依赖上报通道。

> 改之前它是 `canReport ? … : undefined`——而 `canReport` 要求有 `remote.reportMissing`。
> RMS / approval 是纯内置包应用，于是**连 dev 的 console.warn 都没有**，缺键完全静默，
> 只能靠人恰好打开那个页面、恰好盯着那个 tooltip。**发现缺口和上报工单是两件事，不能绑在一个开关上。**

`saveMissing` 随之恒为 `true`（不设它 i18next 根本不回调 handler；有 handler 时不会退去找后端）。
生产 + 无上报通道时 `report()` 直接返回，不记也不攒，避免 `seen` 随会话无界增长。

**② 静态对表（新增）**：`npm run check:i18n` → `scripts/check-i18n.mjs`。

扫**三类**引用，少扫一类就会漏一整片：

1. `t('some.key')` / `exists('some.key')`；
2. `xxxKey="some.key"` 注入式（JSX 属性）——`titleKey` / `hintKey` / `okKey` / `placeholderKey` …；
3. `titleKey: 'some.key'` **对象属性**形式——列定义、表单字段把文案键写成属性。

> ⚠️ **只扫 `t()` 会漏掉注入式那一类**。`<NotFoundState hintKey="rms.notFound.desc">` 就是这种形状，
> 而它恰恰是 2026-11-12 真实缺失的那个键——当时的 t-only 扫描报「0 缺口」。
>
> ⚠️ **只扫 JSX 属性会漏掉对象属性**（后者全仓 769 处，比前者还多）。补上这一类后立刻扫出两个真缺口：
> `labelKey: 'IP'`（字面量当 key 传，靠 humanize 恰好显示成 `IP`）与 approval 的
> `titleKey: 'audit.colBusinessKey'`（键名写错，同组都叫 `cb.col*`）。
>
> 排除两个「名字像文案键但不是」的属性：`settingsKey`（DataTable 列设置持久化）、`storageKey`（localStorage）。

除了「有没有这个键」，还查四件**不会报错**的事：

| 检查 | 不查会怎样 |
| --- | --- |
| 中英键集不对等 | 另一边回落成对方语言 |
| 英文槽为空 | 服务端中文兜底填满，看着像「没翻译」或整行空白 |
| 英文槽里仍是中文 | 复制时漏改，英文界面直接显示中文 |
| 中英占位符不一致 | `{{n}}` 只在中文里有，英文界面那个值**直接消失** |

三个应用一起查，目录源不同：rms / approval 读 `lib/i18n/messages.ts`；IAM 读
`IamConsoleCatalog.java` 的 `new TextDef(code, zh, en)`。

> ⚠️ **Java 目录必须逐字符扫描，不能按行匹配**：长文案会被拆成多行、还会用 `+` 拼接
> （`iam.login.hero.desc` 就是），按行扫会**静默少一条**，而少的那条恰好是最长的文案、最可能没翻。
> 因此解析不出的条目一律计入 `unparsed` 并**报错**——宁可红，不许悄悄跳过。
> 同类坑：判定「是否字面量拼接」不能反过来「从原文删掉 `+` 再比」，文案自己就含 `+`
> （「点右上角「+」新建…」）——要剥掉字符串字面量后看剩下的是不是只有空白与 `+`。

输出结论：缺定义 / 不对等 / 空英文 / 英文含中文 / 占位符不一致（以上 error）、
拼接前缀无任何成员（error）、目录里无人引用（仅提示）、解析不出（error）。
**不进 CI**（用户已决策），本地改完文案跑一次。

**③ 覆盖率视图（管理端）**：`GET /api/v1/admin/i18n/coverage` + 「多语言」页左栏覆盖率列 +「未译条目」面板。

前端治不了第三种形态（服务端合并后键是命中的），只能在**服务端按原始值**比一次：

```
bundle(默认语言).keySet()          ← 基准集 N
bundle(目标语言) 里值为非空的键数   ← 已译 M
缺译 = N - M（列出键名，供逐条补录）
```

> ⚠️ **不能用 `frontendBundle` 算覆盖率**：它按四级兜底合并，缺失会被中文填满，覆盖率永远 100%。
> 本仓已用反向验证确认：把 `bundle` 换成 `frontendBundle`，测试里 `missing` 立刻变成 `[]`。

这个视图与「缺失译文」面板**不是一回事**，两者不可互相替代：

| | 记什么 | 量级 | 谁发现 |
| --- | --- | --- | --- |
| 缺失译文 | 四级兜底**全未命中**（连中文都没有） | 极小 | 前端运行时上报 |
| 未译条目 | 本语言没值、被默认语言兜底 | 可达成百上千 | 只能服务端按原始值比 |

---

## 7. @cim/ui：组件清单与分批

**已落地（P1 + 补齐批次，2026-11-11）**

图标：`icons.tsx` 收**跨应用通用**的内联 SVG（34 个，2026-11-12 由 IAM/RMS 的重复实现合并而来）；领域图标留在各自应用。

命名：组件一律 `Cim` 前缀（参考项目用 `Goat`，本项目不沿用）；已占用语义名的领域组件直接用领域名（`Page` / `Panel` / `DataTable` / `StatusTag` / `FormGrid`），不加前缀以免读起来像第三方。

| 类目 | 组件 | 文件 | 职责 | 明确不做 |
| --- | --- | --- | --- | --- |
| 注入器 | `CimProvider` | `provider.tsx` | 读 `tokens.css` 变量生成 antd `ThemeConfig`，跟随 `data-theme`/`data-cim-density` | 不自立色板 |
| 注入器 | `UiLocaleProvider` / `useUiLabel` / `useUiT` | `locale.tsx` | 翻译函数注入，组件拿 `translate(key)` | 不 import `@cim/i18n` |
| 注入器 | `UiPermissionProvider` / `useCan` / `Can` | `perm.tsx` | 权限判定注入 | 不读各 ap 的 store |
| 注入器 | `UiDictProvider` / `useDict` / `EnumTag` | `dict.tsx` | 字典缓存（按 `code` 拉一次），`EnumTag` 值→标签 | 不直连后端（由调用方给 fetcher） |
| basic | `CimButton` | `basic/Button.tsx` | 按钮（primary/ghost/danger/尺寸/加载） | 不做权限包装（用 `Can`） |
| basic | `CimSpin` | `basic/Spin.tsx` | 加载指示（纯 CSS；`block` 用于路由兜底，保持内容区高度） | 不包裹内容、不做骨架屏 |
| basic | `CimTag` / `CimCheckTag` | `basic/Tag.tsx` | 标签 / 可选中标签（筛选条） | 不做颜色自选 |
| content | `Page` / `PageHead` / `Panel` / `Toolbar` / `EmptyState` | `content/Page.tsx` | 页面骨架（等价 `.page`/`.page-head`/`.panel`/`.toolbar`） | 不做布局系统，不接管路由 |
| content | `CimDivider` | `content/Divider.tsx` | 分隔线（水平/垂直/带文字） | — |
| content | `CimDrawer` | `content/Drawer.tsx` | 侧滑面板 | 不内置表单 |
| content | `CimScrollArea` | `content/ScrollArea.tsx` | 定高滚动容器（统一滚动条样式） | 不做虚拟滚动 |
| data | `DataTable` | `data/DataTable.tsx` | 渲染 + 工具栏 + 列设置 + 服务端分页 + 选择 + 三态 + 可选虚拟滚动 | **不取数、不导出、不做单元格编辑** |
| data | `useColumns` | `data/useColumns.ts` | 列显示/顺序 + localStorage 持久化 | 不碰服务端列定义（见 §12-4） |
| data | `StatusTag` / `ToneTag` | `data/StatusTag.tsx` | 枚举值 → 5 档语义色 | 调用方不能自选颜色 |
| data | `CimDescriptions` | `data/Descriptions.tsx` | 详情栅格（列数/跨列/空值占位） | 不做可编辑详情 |
| data | `CimInfoTable` | `data/InfoTable.tsx` | 紧凑键值表（配方参数/审计明细这类） | 不做分页 |
| data | `CimSteps` | `data/Steps.tsx` | 阶段流转条（当前/完成/失败） | 不做流程编排 |
| data | `CimTabs` | `data/Tabs.tsx` | 页签（受控/非受控） | 不做路由联动 |
| data | `CimTree` | `data/Tree.tsx` | 组织树/菜单树（展开、勾选、拖拽排序） | 不加载数据 |
| data | `CimCollapse` | `data/Collapse.tsx` | 折叠面板（分组表单/日志段） | — |
| data | `KpiCard` / `KpiGrid` | `data/KpiCard.tsx` | 指标卡（图标+标签+值+副标题+左侧色条）/ 自适应网格 | 不依赖路由；要跳转由调用方包 `<Link>` |
| form | `FormGrid` | `form/FormGrid.tsx` | 配置驱动表单，判别联合 `kind`：text/password/textarea/number/select/switch/date/custom | 不做校验规则 DSL |
| form | `CimField` | `form/Field.tsx` | 单字段外壳（标签/必填/错误/提示/单位） | 不做布局 |
| form | `CimInput` | `form/Input.tsx` | 输入框（前后缀、单位、清除） | — |
| form | `CimInputNumber` | `form/InputNumber.tsx` | 数字输入（精度/步进/单位/空值） | — |
| form | `CimSelect` | `form/Select.tsx` | 下拉（可搜索/多选/清空/分组） | 不内置字典（用 `useDict` 传 options） |
| form | `CimDatePicker` / `CimDateRangePicker` / `CimTimePicker` | `form/DatePicker.tsx` | 日期/区间/时间，值统一为 ISO 字符串 | 不暴露 dayjs 对象给业务 |
| form | `CimSwitch` | `form/Switch.tsx` | 开关（带文案位） | — |
| form | `CimChoice` | `form/Choice.tsx` | 单选/多选组（按钮式/卡片式） | 不做联动 |
| form | `CimUpload` | `form/Upload.tsx` | 上传（手动/自动、大小与类型限制、进度） | 不决定存储位置，由调用方给 action |
| feedback | `CimModal` | `feedback/CimModal.tsx` | 弹窗（焦点/Esc/滚动锁由 antd 保证） | 不内置表单 |
| feedback | `UiToastProvider` / `useToast` / `useConfirm` | `feedback/message.tsx` | 全局消息与二次确认（`App.useApp()` 上下文版，继承主题） | 不用 antd 静态 message、不用 `window.confirm` |
| feedback | `InlineAlert` | `feedback/InlineAlert.tsx` | 行内提示块（`err`/`ok`/`warn`/`info` 四色调） | 不含重试按钮（由调用方放在块后） |
| feedback | `CimTooltip` | `feedback/Tooltip.tsx` | 文字提示（超长省略号场景） | — |
| feedback | `CimPopconfirm` | `feedback/Popconfirm.tsx` | 气泡确认（危险动作） | 不做异步 loading 编排 |
| feedback | `CimPopover` | `feedback/Popover.tsx` | 气泡卡片 | — |
| layout | `CimSplitter` | `layout/Splitter.tsx` | 可拖拽分栏，**配置驱动** `panels` | 不用 children（antd `Splitter.Panel` 是 `() => null`，隔层即失效） |

`DataTable` 的实际契约：

```ts
interface DataTableProps<T> {
  columns: Array<{
    key: string;
    titleKey: string;                 // 必填：不给 `title: ReactNode` 的口子
    width?: number; align?: 'left' | 'center' | 'right';
    mono?: boolean;                   // 编码/时间戳等宽
    hiddenByDefault?: boolean;
    render?: (row: T) => ReactNode;
    sortable?: boolean;               // 必须配合 onSortChange，否则不生效
  }>;
  rows: T[];
  rowKey: (row: T) => string;
  loading?: boolean;
  error?: string | null;              // 非空 → 整块替换为可重试错误态
  onRetry?: () => void;
  actions?: ReactNode;                // 工具栏左侧
  search?: { value: string; onChange: (v: string) => void; placeholderKey?: string };
  onRefresh?: () => void;
  settingsKey?: string;               // 传了才启用列设置（含持久化）
  selectedKeys?: string[];
  onSelectionChange?: (keys: string[]) => void;
  pagination?: { page: number; size: number; total: number; onChange: (p, s) => void };
  sort?: { key: string; dir: 'asc' | 'desc' };
  onSortChange?: (key: string, dir: 'asc' | 'desc' | null) => void;
  rowClassName?: (row: T) => string;  // 行语义色仍走 tokens
}
```

**后续批次**

| 批次 | 组件 | 说明 |
| --- | --- | --- |
| P2 | 骨架屏 / 空态插图 | 现在只有文字空态；大屏与弱网现场反馈后再做 |
| P3 | `Layout`、`TabBar`、`MenuTree`、`LanguageSwitcher`、`NotificationBell` | 见 §8，最后做 |

---

## 8. @cim/shell：外壳是最后一个

`Layout` 三份已分叉（288/178/156），且**菜单结构本身不同**（IAM 四段 / RMS 三组 / approval 四组）。所以先做组件、后做外壳。

### 8.1 定稿：配置驱动 + 插槽兜底（2026-11-11，关闭 §12-1）

动手前实测三份 `Layout` 的差异，结论比预想的干净——**骨架逐行相同，差异只有两处**：

| 差异点 | IAM | RMS | approval | 归属 |
| --- | --- | --- | --- | --- |
| 菜单来源 | 后端 `sys_menu` 树 | 前端静态 `GROUPS` | 前端静态 `NAV_GROUPS` | **数据** → 映射成 `ShellNavGroup[]` |
| 菜单项形态 | 图标 + 文案 + 副标题（`.desc`） | 图标 + 文案 | 图标 + 文案 | 数据（`desc?` 可选） |
| 分组头 | 可折叠（持久化） | 静态 | 静态 | `collapsibleGroups` 开关 |
| 顶栏右侧 | 超管徽标 + 语言 | 超管徽标 + 通知铃 + 语言 | 身份切换 + 通知铃 + 语言 | **插槽** → `roleBadge` + `topbarExtra` |
| 用户块 | 有 | 有 | 无 | `user?: null` |
| 窄屏 | ≤900px 抽屉 | 收缩图标态 | 收缩图标态 | `mobileBreakpoint?` |
| 登出 | 清菜单+页签→/login | 清页签→/login | 清身份→/ | 回调 `onLogout` |

判据一句话：**结构性差异进模型，内容性差异进插槽**。菜单的「怎么来」是结构、菜单的「长什么样」也是结构（五家都一样），只有顶栏右侧那块是真·内容（每家放的东西不同），所以模型 + 一个插槽就够，不需要整套 `<Shell.Side>` 组合件。

**为什么组合件在这里是错的**：组合件意味着每个 ap 自己写「遍历分组 → 过滤权限 → 判激活态 → 渲染图标/文案/副标题」这段循环，三份还是三份，只是把 `<div>` 换成了 `<Shell.Side>`。§10.3 记录的 antd `Splitter.Panel` 缺陷是同一个道理的另一面：**组合件的隐式契约（子元素 props）比配置的显式契约更容易出错**。

### 8.2 落地形态

| 导出 | 文件 | 职责 | 明确不做 |
| --- | --- | --- | --- |
| `ConsoleShell` | `ConsoleShell.tsx` | 四段式框架：侧栏（品牌/菜单/分组/底部提示）+ 顶栏（开关/徽标/环境/插槽/主题/用户/登出）+ 页签区 + 内容 + footer | 不取数、不认识路由表、不持有登录态 |
| `TabStrip` | `TabStrip.tsx` | 页签条：滑动胶囊指示器、溢出滚动箭头、右键菜单 | 不持有页签状态（`tabs` 从外部进） |
| `createTabStore` | `createTabStore.ts` | 页签 store 工厂（打开/关闭/关闭右侧/关全部 + 选中相邻签语义） | 不含 UI |
| `useShellTabs` | `useShellTabs.ts` | 把 store 绑成 `TabStrip` 要的回调组（含关闭后 `navigate` 到哪） | 不解析标题（`titleOf` 由应用注入） |
| `ShellNavGroup` / `ShellNavItem` / `ShellLabels` / `ShellTabs` | `types.ts` | 契约 | — |
| 7 个 chrome 图标 | `icons.tsx` | 侧栏开关/主题/登出/盾牌/chevron/关闭 | 不做业务图标集 |

**存储键沿用原样**：`storageKey="iam"` → `iam-sidebar-collapsed` / `iam-sidebar-groups`，与改造前逐字一致，用户升级后侧栏状态不丢。

**文案走注入字符串而不是 key**（详见 `types.ts` 头部注释）：数据组件的 `titleKey` 是为了「切语言表头重算」；外壳的 label 在 `Layout` 每次 render 时重建（`Layout` 本身订阅了 i18n），传字符串不会出现不重算的问题，反而免去让外壳认识五个 ap 的键空间。

### 8.3 体量对比

| 项 | 改造前 | 改造后 |
| --- | --- | --- |
| `Layout.tsx` ×3 | 622 | 443（各自只留「菜单映射 + 插槽 + 主题/登出绑定」） |
| `TabBar.tsx` ×3 | 848 | **0**（→ `TabStrip` 290） |
| `tabStore.ts` ×3 | 353 | 45（各 15 行，只定固定签） |
| `@cim/shell` | — | 992 |
| 外壳逻辑份数 | **3** | **1** |

净减 343 行不是重点——重点是「侧栏塌陷、页签联动、关闭后跳哪」这些**易错的交互语义**从三份变成一份。P3 期间就抓到一个只在共享包里才暴露的坑：`useShellTabs` 每次 render 都 `.map` 出新数组，若 `TabStrip` 的 effect 依赖这个数组，`setIndicator` 会触发 render → effect 再跑 → 无限循环；改成依赖**内容签名**（`path + label` 拼接）才正确。

---

## 9. 工程化：workspaces 源码直引

**决策**：根 `package.json` 建 npm workspaces，`@cim/*` 以 **TS 源码**被应用直接编译（不经 dist），改组件三个 app 同时热更。

```jsonc
// 根 package.json（新增）
{ "private": true, "workspaces": ["platform/web/packages/*", "business/*/web"] }
```

每个应用的 `vite.config.ts` 增加：

```ts
resolve: { alias: { '@cim/ui': path.resolve(__dirname, '../../../platform/web/packages/ui/src') } },
server:  { fs: { allow: ['.', '../../../platform/web/packages'] } },   // 允许读根外的源码
```

`tsconfig.json` 同步加 `paths`；`@cim/notify-client` 从 `file:` 依赖改为 workspace 依赖（同一次迁移完成，避免两种机制并存）。

**为什么不选另两条路**：私有 registry 对「单仓 5 个应用」不划算；保持 `file:` + 各自 `tsc` 会导致**改一个 token 要 rebuild 五次**，且版本容易漂——这正是现在 i18n 三份实现的成因。

**代价**：一次动 5 个 `vite.config.ts` + `tsconfig.json`；`ci` 需保证 `npm install` 在根执行。

---

## 10. 落地批次与验收标准

| 批次 | 内容 | 验收 |
| --- | --- | --- |
| **P0** ✅ | `@cim/theme`（tokens + 密度 + 明暗 + 状态映射）+ 抽取设计系统 CSS | 三个 ap 删除本地副本后构建通过；样式等价性 + 运行时 CSSOM 双重验证，见 §10.1 |
| **P1** ✅ | `DataTable` + 页面骨架 + `FormGrid` + `CimModal` + `StatusTag`，补齐 6 类目组件 | 组件层用 `DeviceAreaPage` 单页验证，见 §10.2 / §10.3 |
| **P2** ✅ | 消息层（`useToast` / `useConfirm`）+ `DataTable` 虚拟滚动 + 三应用路由级拆包 | 三端消息与首屏体积对比，见 §10.4 |
| **P3** ✅ | `@cim/shell`（`ConsoleShell` / `TabStrip` / `createTabStore` / `useShellTabs`） | 外壳模型定稿后实施；三端菜单与权限表现一致，见 §10.5 |
| **P4** ✅ | `@cim/data`（`useResource` + `useDebounced`）+ RMS 首批 3 页迁到组件层 | 3 个真实页面 + 20 项断言，见 §10.6。**双实例传输层未合并**（决策见 §12-2） |
| **P5** ✅ | `@cim/i18n`（`createI18n`）+ 三应用 `lib/i18n.ts` 收成声明式适配 | 包级 25 项 + 应用级 15 项断言，见 §10.7。**RMS/approval 仍走内置包**（原因见 §6.2） |
| **P6** ✅ | 第二批页面迁移：SpecPage / DeviceAuthPage / ExperimentPage / QualificationPage + 共享 `SpecEditModal` | 真页面 + 8084 接口桩 + 6 个场景 33 项断言，见 §10.8 |
| **P7** ✅ | 第三批页面迁移：DevicePage / BodyTemplatePage / SpecTemplatePage + `DeviceAreaPage` 对齐 `useResource` | 真页面 + 8084 接口桩 + 10 个场景 40 项断言 + `DeviceAdminTest` 6/6，见 §10.9。**设备搜索补上 IP 匹配**（唯一服务端改动） |
| **P8** ✅ | 中页三张：AuditLogPage / ComparePage / DeviceRecipePage。顺带补台组件三个缺口：`Panel` 升成带标题栏、`DataTable` 加 `flat`、`CimTree` 加 `labelNode`/`searchText` | 真页面 + 8084 接口桩 + 4 个场景 12 项断言，见 §10.10。**筛选拆 `draft`/`applied`**、**抽屉详情按 `id` 取消竞态** |
| **P9** ✅ | 特型两页：DashboardPage（七路请求合成一个 `useResource` + 失败路数上报）/ EcSvPage（假 tab → `CimTabs` + 每 tab 绑 `enabled`） | 真页面 + 8084 接口桩 + 2 个场景 7 项断言，见 §10.11。**首屏只发 2 个请求**（懒挂载生效） |
| **P10** ✅ | RecipeLibraryPage + `RecipeDetailDrawer`（含 `DiffTable` 联动）：四处 `modal-backdrop` → `CimModal`，版本抽屉 → `CimDrawer` | 真页面 + 8084 接口桩 + 9 项断言，见 §10.12。**解析/校验并发取数**，修「A 的校验画到 B 上」 |
| **P11** ✅ | SignoffPage：受控多选 + 批量条 + 四个弹窗 + 详情抽屉 | 真页面 + 8084 接口桩 + 6 项断言，见 §10.13。时间线**刻意不换 `CimSteps`**（语义会失真） |
| **P12** ✅ | IntegrationPage（七面板）+ `BatchOpsModal`：基础字典顶层一次下发、`window.prompt` → 原因弹窗 | 真页面 + 8084 接口桩 + 14 项断言，见 §10.14。**字典请求 15 → 10 条** |
| **P13** ✅ | 两个页面级取数组件：`ChamberPanel` / `DeviceDetailDrawer`（这是本轮唯一减行的一批） | 真页面 + 8084 接口桩 + 8 项断言，见 §10.15。顺带修掉「请先选择机台」的误导文案 |
| **P14** ✅ | IAM 首批五页：AuditLog / Lockouts / Sessions / Roles / Admissions（另有 `api.get` 补 `signal` 透传） | 真页面 + 8081 契约桩 + 11 场景，见 §10.16。修「表格显示 A、写操作发给 B」 |
| **P15** ✅ | IAM 第二批六页：Dashboard / Settings / AppMgmt / OrgGrants / PermissionsAdmin / Profile（另有 `CimInput.autoComplete`） | 真页面 + 8081 契约桩 + 13 场景（累计 24），见 §10.17。字典请求合成一次 |
| **P16a** ✅ | IAM 用户页与组织页：`UsersPage`（归属面板按需取数）/ `OrgPage`（手写递归树 → `CimTree`） | 真页面 + 8081 契约桩 + 7 场景，见 §10.18。`labelNode` + `searchText` 成对使用 |
| **P16b** ✅ | IAM 菜单页：`MenusAdminPage`（手写递归 `TreeRow` → `CimTree`、9 个原生控件 → 条件字段 `FormGrid`）；台组件 `components.css` 补 `.cim-field > .ant-switch` | 真页面 + 8081 契约桩 + 8 场景 22 项断言，见 §10.19。「上级」候选排除自身与后代 |
| **P16c** ✅ | IAM 角色页：`RolesAdminPage`（列表 → `DataTable`、`.tabs` → `CimTabs`、三份资源拆开取数） | 真页面 + 8081 契约桩 + 8 场景 26 项断言，见 §10.20。授权回包 → 可编辑 Set |
| **P16d** ✅ | IAM 多语言页：`I18nAdminPage`（三合一 `loadAll` → 三份资源、手写 table + pager → `DataTable`、内联表单 → `CimModal`） | 真页面 + 8081 契约桩 + 8 场景 24 项断言，见 §10.21。关键词走 `useDebounced` |
| **P17** ✅ | approval 四页：`AuditPage` / `DonePage` / `InitiatedPage` / `DashboardPage`（另有 `api.ts` 补 `signal` 透传） | 真页面 + 8085 契约桩 + 13 场景，见 §10.22。已办改「全量取回 + 本地分页」，工作台 6 路 `allSettled` |
| **P18** ✅ | approval 两页：`CallbacksPage`（三表合一取数）/ `TodoPage`（勾选交给 `DataTable`，四弹窗换 `CimModal`） | 真页面 + 8085 契约桩 + 16 场景，见 §10.23。刷新后清空勾选 |
| **P19** ✅ | approval 两页：`DefinitionsPage`（发起弹窗动态表单行）/ `DesignerPage`（只迁页头/查看弹窗/消息，画布保留） | 真页面 + 8085 契约桩 + 10 场景，见 §10.24。修发起弹窗自激请求循环与草稿串台 |
| **P20** ✅ | approval 三个共享弹窗 + 企微回调页：`DetailModal` / `ResubmitModal` / `CompleteModal` / `WeComCallbackPage`（并删旧 `Modal`/`ToastHost`/`toastStore`） | 真页面 + 8085 契约桩 + 8 场景，见 §10.25。详情取数失败改为窗内可重试 |

### 10.1 P0 实施记录（2026-11-11）

**做了什么**

| 改动 | 结果 |
| --- | --- |
| 根 `package.json` 声明 workspaces | 仅声明（含 `platform/web/packages/*` 与 5 个应用），**P0 未执行根 `npm install`**：应用经 vite alias 源码引用，暂不写 `dependencies`（写而不装会让 `npm ci` 失败），P1 一并切换 |
| `@cim/theme` | `tokens.css`（97 行令牌 + 暗色）+ `theme.ts`（读写/密度）+ `status.ts`（5 档语义 + 3 个已核实域的映射表） |
| `@cim/ui` | `base.css` / `shell.css` / `ui.css` / `index.css`，共 1245 行；`index.ts` 为空壳待 P1 |
| 三个 ap | `main.tsx` 增 `import '@cim/ui/index.css'`（早于本地 `styles.css`）；`styles.css` 删除公共前缀；`lib/theme.ts` 瘦成适配层（绑定本 ap 存储键）；vite/tsconfig 加 alias 与 `server.fs.allow` |

**净效果**：三份 `styles.css` 各删 1340 行（共 4020 行），换成 1 份 1245 行包 + 3 份各自保留段 → **净减 2680 行重复**。

**验证方式（不靠"看着差不多"）**

1. **抽取是纯搬运**：包文件对原 `styles.css` 第 7–103 / 104–164 / 165–768 / 769–1340 行做**字节包含**校验，四段连续无重叠（97+61+604+572 = 1334 行全覆盖），4/4 ✓。
2. **保留段零改动**：各 ap 新 `styles.css` 第 6 行起，与 `git show HEAD` 版本第 1341 行起 md5 一致，3/3 ✓。
   > 由此可得：原文 = 应用头注释 + 四个包文件 + 应用保留段，**逐字节可还原**，CSS 层面不可能产生视觉差异。
3. **运行时 CSSOM**：把三个 ap 的构建产物 CSS 注入空白页，用 CDP 读计算样式，12 项断言全过（浅色/暗色双主题、令牌解析、`.panel` 组件样式、`table.data` 字号、密度档 40px 触控区）——IAM 273 条规则 / RMS 367 / approval 509。

**计划与实际的三处偏差（原判断有误，已修正认知）**

| 原计划 | 实际 | 结论 |
| --- | --- | --- |
| 抽取「5 个 md5 相同文件」 | 只有 `theme.ts` 真正可抽 | `format.ts` 是 **IAM 域专用**（全部用 `iam.audit.type.*` 键，rms 只用到其中 `fmtDateTime`，其余是死代码）；`Perms.tsx` / `ProtectedRoute.tsx` / `usePermission.ts` 依赖各 ap 的 `authStore` 与 router，属 `@cim/shell`（P3）范畴。**逐字节相同 ≠ 可上提**，共享前提是"不依赖应用运行时" |
| `format` 放进 `@cim/ui` | 未做 | `ui` 不得依赖 `i18n`，而现有 format 直接调 `i18next.t`；要么把文案当参数传入，要么等 P2 统一 i18n 后再抽。留到 P1 |
| `Layout`/`TabBar` 属 shell | `shell.css` 暂放 `@cim/ui` | 三份 CSS 的前 1340 行是**整块**（含侧栏/顶栏/页签），强行按语义拆会切碎选择器组；P3 建 `@cim/shell` 时再按段迁移，届时仍是纯搬运 |

**顺带修掉的缺陷**：`rms-ap` 的 `lib/theme.ts` 是从 IAM 整体拷贝的，存储键沿用 `iam-theme`。同一域名不同路径部署时（`/iam`、`/rms`）localStorage 同源共享，两个应用的明暗偏好会互相覆盖。已改为 `rms-theme`（用户历史偏好会重置一次，影响可忽略）。

**遗留**：`--bg/--panel/--primary` 等现有令牌未加 `--cim-` 前缀（设计稿 §4.1 的理想形态）。改名需触碰三个应用约 4000 处引用，风险与收益不匹配，暂缓；新令牌（`--cim-status-*`、`--cim-hit`、`--cim-row-h`）已按规范命名。

---

### 10.2 P1 实施记录：组件层落地（2026-11-11）

**参考实现审计（`chengdu_jt` MES 前端，Vue 3 + Element Plus）**

| 项 | 事实 |
| --- | --- |
| 体量 | 75 个组件 / 16 725 行，分 11 个类目（basic·chart·content·custom·data·feedback·form·navigation·others·search·diyIcon），统一 `Goat*` 前缀 |
| 单体 | `GoatViewTable` 1927 行、`GoatTable` 1057 行、`GoatContentBottom` 862 行 |
| 接口 | 全部为 `props: ['options']` 单对象（`<goat-table :options="{...}" />`），无类型约束 |
| 数据 | `GoatTable` 自己分页（客户端）、自己导出 Excel、自己挂右键菜单、自己编单元格 |
| 文案 | **无 i18n**（`package.json` 无 i18n 依赖，标签硬编码中文/韩文） |
| 高度 | `utils/height.js` 用 50+ 个近乎相同的函数算高度（`getTableHeightByTwoLineSearchTwoThirdsInHalf` 之类），靠 `minus` 硬编码补偿 |

**借鉴 / 不借鉴**

| 参考做法 | 我们的取舍 | 理由 |
| --- | --- | --- |
| 按类目分目录 + 统一前缀 | ✅ 采纳（`content/data/form/feedback` + `Cim*`/领域名） | 一眼知道组件归哪类 |
| 表格工具栏（动作 + 搜索 + 计数 + 列设置 + 刷新） | ✅ 采纳 | 现仓 22 处 `.toolbar` 各写一遍 |
| 列显示/隐藏 + 顺序可调 | ✅ 采纳并**加持久化**（`settingsKey` → localStorage） | 原实现刷新即回默认 |
| 行语义色由后端字段驱动（`rowColor`/`styleCode`） | ⚠️ 改造采纳：只暴露 `rowClassName`，语义档来自 `@cim/theme/status` | 原做法让后端能直接指定颜色，等于把配色决策外泄 |
| 服务端视图模型下发列定义（`useViewColumn(viewId)` → `/ViewModelDefAp/...`） | ❌ 本期不做，列入 §12 待定 | 我们后端无对应表；先做成 `useColumns(settingsKey)`，将来接后端只需换数据源 |
| 单 `options` 对象传参 | ❌ 不采纳，改判别联合 + 泛型 | 无类型提示、无跳转定义；TS 下等于放弃重构安全性 |
| 组件内自带分页/导出/编辑 | ❌ 不采纳，只做渲染层 | 1057→1927 行的膨胀就是这么来的；页面需要时自行组合 |
| `utils/height.js` 高度计算 | ❌ 不采纳 | 50+ 个魔法 `minus` 无法维护；用 antd Table 的 `scroll` + flex 布局，由 CSS 决定高度 |
| 无 i18n | ❌ 明确反向：`titleKey` + `UiLocaleProvider` 注入 | 切语言时表头必须重算 |

**决策变更（重要，覆盖先前结论）**

先前 §11 写「antd 不进入业务侧」。实际需求是把组件做成**业务可直接用的一套**，而 React 生态里表格的虚拟滚动、日期区间、树选择、上传等自研成本远高于收益。故调整为：

> **antd 作为 `@cim/ui` 的内部交互层，业务代码不直接 import antd。**

- 主题不另立色板：`provider.tsx` 运行时读 `tokens.css` 的 CSS 变量喂给 antd `ConfigProvider`，明暗/密度切换经 `MutationObserver` 跟随（§2.2 仍然成立）。
- 代价：产物体积上涨（RMS 由约 0.6 MB 升至 **1.3 MB / gzip 388 KB**，IAM 与 approval 因只用到 Provider 为 520/530 KB / 156/168 KB）。后续用路由级 `lazy()` 拆分，不引入新依赖解决。
- 前置事实修正：动工前核查发现"我们系统用的 react+antd"并不成立 —— 4 个前端均**未安装** antd，源码 0 处引用，仅 `platform/web/package.json` 有一条声明。为避免"两套技术栈并存"，本次统一在三个应用安装 `antd@5.21.4`；`platform/web` 的既有声明（`^5.21.0`）与之兼容，保留不动（该包暂不参与构建）。

**工程接线（坑在依赖解析）**

| 问题 | 处理 |
| --- | --- |
| `@cim/ui` 源码在工程根之外，其 `import 'antd'` 从 `platform/web` 上溯找不到业务 `node_modules` | 各应用 vite `resolve.alias.antd` 指向本应用副本 |
| 同上，`import 'react'` 也落空 → 两份 React 风险 | 各应用 `resolve.dedupe: ['react','react-dom']` |
| tsc 报 `Cannot find module 'react'`（共享包内） | 各应用 tsconfig `paths` 映射 `react`/`react-dom` → `node_modules/@types/*` |
| antd 的样式改为 CSS-in-JS，无 CSS 引入 | 无需改 `main.tsx` 的样式顺序；`components.css` 只做少量对齐 |

**页面迁移样板**：`business/rms-ap/web/src/pages/DeviceAreaPage.tsx` 全量改写。
旧实现里的手写结构对照：`<table className="data">` + 手工 thead/tbody + `colSpan` 空态 → `DataTable`；`useState(loading)` 三态 → `loading/error`；`.modal-backdrop/.modal-head/.modal-body/.modal-foot` → `CimModal`；`.form-grid` + 4 个 `.field` → `FormGrid`；`.page-head` → `PageHead`。页面只剩取数与业务动作。

**验证（17 项运行时断言，全过）**

用临时探针页（已删除）渲染真实组件 + 假数据，CDP 读计算样式与 DOM：

| 断言 | 结果 |
| --- | --- |
| 表头背景取自 `--panel-2` | `rgb(246,248,251)` ✓ |
| 单元格字号 `--fs-sm` | `12.5px` ✓ |
| 暗色切换后表头 | `rgb(18,28,47)`（`#121c2f`）✓ |
| `ACTIVE`/`PENDING_SIGN` 语义色 | `rgb(13,138,85)` ok / `rgb(168,106,18)` warn ✓ |
| 工具栏计数 | 「共 3」✓ |
| 搜索受控过滤 | 3 行 → 2 行 ✓ |
| 列设置 | 弹层 4 行 → 取消一列后表头 3 列 ✓ |
| 列偏好持久化 | `cim.columns.probe` 写入正确 JSON ✓ |
| 列顺序调整 | 首列由「编码」变「名称」✓ |
| `CimModal` + `FormGrid` | 弹窗打开、3 字段、标签 uppercase、标题走注入翻译「新建」✓ |

三个应用 `tsc + vite build` 均通过（RMS 3198 模块 / 10.9s）。

**遗留**

1. 产物体积：RMS 1.3 MB，需路由级 `lazy()`（P2）。—— **已在 §10.4 解决**（拆为 19 个页面 chunk，首屏 index 103 KB）。
2. `FormGrid` 暂缺 `date` 字段（需 dayjs 值转换口径，避免与后端 ISO 字符串语义打架）—— **已在 §10.3 补齐**（对外只进出 ISO 字符串）。
3. 其余 22 个 RMS 页面、21 个 IAM 页面未迁移，仍用旧的手写结构（两套并存期需明确"新页面一律用组件"）。

### 10.3 P1 补齐批次：6 类目组件全量落地（2026-11-11）

§10.2 只交了首批 9 个文件（`DataTable` / `FormGrid` / `CimModal` / `Page` 骨架 / `StatusTag` / `useColumns` / 注入器）。参考实现有 75 个组件，光"表格 + 弹窗"远不够页面直接用，故本批按类目补齐。

**新增体量**

| 类目 | 新增文件 | 行数 |
| --- | --- | --- |
| basic | `Button` / `Tag` | 202 |
| content | `Divider` / `Drawer` / `ScrollArea`（`Page` 已于 P1 交） | 189 |
| data | `Descriptions` / `InfoTable` / `Steps` / `Tabs` / `Tree` / `Collapse` | 669 |
| form | `Field` / `Input` / `InputNumber` / `Select` / `DatePicker` / `Switch` / `Choice` / `Upload` | 928 |
| feedback | `Tooltip` / `Popconfirm` / `Popover`（`CimModal` 已于 P1 交） | 162 |
| layout | `Splitter` | 122 |
| 注入器 | `perm.tsx` / `dict.tsx` | 262 |
| 样式 | `components.css` 追加 | +182 |
| 入口 | `index.ts` 统一导出 | +61 |
| **合计** | 24 个新文件 + 3 个改动 | **约 +2 900 行**（含注释与类型） |

**本批修掉的设计缺陷**

| 缺陷 | 现象 | 处理 |
| --- | --- | --- |
| `CimSplitter` 用 children 传面板 | antd `Splitter.Panel` 实现是 `() => null`，`Splitter` 只读直接子元素的 props 来摆布局；中间隔一层自定义组件后左面板**完全不渲染** | 改为**配置驱动**：`panels: SplitterPanelConfig[]`，面板内容走 `render`。这是配置驱动优于组合件的一个硬证据（对应 §12-1 的倾向） |
| `FormGrid` 缺 `date` 字段 | P1 遗留（怕与后端 ISO 字符串语义打架） | 本批补：内部 `dayjs` ↔ ISO 字符串双向转换，对外**只进出字符串**，`CimDatePicker` 同理，业务侧永不接触 dayjs 对象 |
| `CimInputNumber` formatter/parser 类型不匹配 | antd `formatter` 返回 `string` 但 `value` 是 `number`，TS 报错 | 去掉自定义 formatter，改 `onChange: (v: number \| null)`，精度交给 `precision` |
| `CimTree` 拖拽落点语义推错 | `onDrop` 的 `dropPosition` 正负与 `dropToGap` 组合有四种含义 | 按 `info.dropToGap` + `dropPosition` 正负判定 before / after / inside 三态 |

**验证（45 项运行时断言，全过）**

同 §10.2 手法：临时探针页（已删除）渲染真实组件 + 假数据，无头 Chrome 经 CDP 读 DOM 与 `getComputedStyle`。断言按 6 个类目组织，每项含「渲染成功 / 关键计算样式等于 token / 交互结果符合预期」三类检查之一或多条。

下表列出其中可量化、有确定数值的代表项：

| 断言 | 结果 |
| --- | --- |
| 主色 `--primary` 透传到 antd | `#1f5fe0`（亮）/ `rgb(79,131,247)`（暗）✓ |
| 语义 ok 色 | `#0d8a55` → `rgb(13,138,85)` ✓ |
| 面板背景 `--bg` | 亮 `#eef1f6` / 暗 `#06090f` ✓ |
| 表头背景 `--panel-2` | 亮 `rgb(246,248,251)` / 暗 `rgb(18,28,47)` ✓ |
| `table.data` 单元格字号 `--fs-sm` | `12.5px` ✓ |
| 密度 `touch` 档 | 字号 `16px`、行高 `40px` ✓ |
| 计数文案 | 「共 3」✓（走 `UiLocaleProvider` 注入，非硬编码） |
| 搜索受控过滤 | 3 行 → 2 行 ✓ |
| 列设置 | 4 列 → 取消一列后表头 3 列，偏好写入 `cim.columns.*` ✓ |
| 列顺序调整 | 首列由「编码」变「名称」，刷新后保持 ✓ |
| `CimModal` + `FormGrid` | 弹窗打开、字段齐全、标签大写、标题走注入翻译 ✓ |
| 三应用 `tsc + vite build` | 全部通过（RMS 3198+ / IAM 3211 / approval 3206 模块） ✓ |

断言数演进：42/44（`Splitter` 左面板未渲染 + 拖拽无效）→ 修 `Splitter` 后 44/44 → 补 `Upload` 后 **45/45**。这个"先不过再修"的过程留在结论里，是因为 `Splitter` 那个坑（`Panel` 是空组件）在全网文档里几乎没有提示，属易复发的类型。

**产物体积（本批后）**

| 应用 | JS（minify） | gzip |
| --- | --- | --- |
| RMS（用全部组件） | 1.47 MB | 437 KB |
| IAM（只用 Provider） | 538 KB | 164 KB |
| approval（只用 Provider） | 543 KB | 176 KB |

RMS 因新增 `DatePicker` 把 dayjs 全量 locale 拉进来涨了约 170 KB。仍走 §10.2 的结论：用路由级 `lazy()` 拆，不为此删组件。

**工程接线补充**

approval 侧 `tsconfig.json` 漏了 `dayjs` 的 `paths`（`vite.config.ts` 已加 alias），表现为 `tsc` 报 `Cannot find module 'dayjs'` 而 `vite build` 与 dev 均正常 —— 说明 **tsc 的 `paths` 与 vite `alias` 是两套配置，必须同时改**。

### 10.4 P2 实施记录：消息层 · 虚拟滚动 · 路由级拆包（2026-11-11）

三件事的共同点：都不是"加组件"，而是**收掉一种各页面重复的写法**。判断标准仍是"能不能让页面少写代码、且写错的空间变小"。

**1. 消息层 `UiToastProvider` / `useToast` / `useConfirm`（`feedback/message.tsx`）**

改造前四种写法并存：RMS/approval 页面用 `useState('')` 在页顶挂提示条（不自动消失、成功失败同色、切页即丢）；确认用 `window.confirm()`（阻塞主线程、不可主题化）；少数地方手写 `.modal` 三件套。

| 取舍 | 决定 | 理由 |
| --- | --- | --- |
| antd 静态 `message.success()` | ❌ 不用 | 拿不到 `ConfigProvider` 主题，暗色下弹出来仍是浅色，z-index 也不与其它浮层共享 |
| `App.useApp()` 的上下文版 | ✅ 采用 | 与主色/密度/语言同源；`UiToastProvider` 放在 `CimProvider` **内部**、业务 `<App/>` **外部** |
| 容器 DOM | `component={false}` | antd 的 `<App>` 默认渲染 `<div class="ant-app">`，套在最外层会多一层块级容器，破坏 `.app` 的 100vh 布局；关掉后只留上下文，DOM 零变化 |
| 确认返回值 | `Promise<boolean>` | 调用方 `const ok = await confirm({...}); if (!ok) return;` —— 比回调更难过写成"点了取消还继续执行" |

内置按钮文案走 `useUiLabel`；业务消息（`已删除`）由调用方 `t()` 后传入 —— 那是数据，不是组件文案。

**2. `DataTable` 虚拟滚动（`virtual?: number`）**

传视口高度即启用 antd 的 `virtual`。适用「一次给全量」的长列表（日志/审计/参数明细），不适用服务端分页（一页 20 行没有收益还丢分页语义）。

antd 虚拟表格的两个硬约束已内建处理：`scroll.x` 必须是数字（`'max-content'` 不可用）→ 未给时按列宽求和兜底；每列必须有 `width` → 缺失时按 160 兜底并 `console.warn` 点名缺哪几列（不静默降级）。

**3. 路由级拆包（三应用）**

| 应用 | 改法 |
| --- | --- |
| RMS | 19 个业务页 `lazy()` + `lazyRoute(Page, permCode)` 辅助函数（把 `Suspense`+`RequirePerm`+页面合成一个 element）；登录/回调/403/404 保持同步加载 |
| IAM | 路由由后端菜单下发，故改在 `PAGE_REGISTRY`：值由组件改为 `lazy(() => import(...))`，`RoutePage` 内套 `Suspense` |
| approval | 9 个页面 `lazy()`；404 同步 |

`Suspense` 一律放在 Layout 的 `<Outlet/>` **内部**（路由 element 上），不是 `Routes` 外层 —— 放外层的话切页时侧边栏和顶栏会一起被兜底替换，闪一下再回来。

**⚠️ 拆包后的第二个坑：共享依赖要有归属。** 只加 `lazy()` 时，rollup 会把"第一个用到 antd Table 的页面"当成它的家 —— 实测 `DeviceAreaPage` 的 chunk 达 **613 KB**（表、弹窗、表单全在里面），首屏反而没小多少。补 `build.rollupOptions.output.manualChunks` 按 `vendor-react` / `vendor-antd` / `cim-ui` / `vendor` 分组后才正常。

| 应用 | 改前（单 chunk） | 改后首屏 index | 改后 vendor 三块 | 页面 chunk |
| --- | --- | --- | --- | --- |
| RMS | 1472 KB / gzip 437 | **103 KB** / 34 | 1158 KB / 370 | 19 个，最大 35 KB |
| IAM | 538 KB / gzip 164 | **33 KB** / 11 | 559 KB / 185 | 15 个，最大 15 KB |
| approval | 543 KB / gzip 176 | **62 KB** / 23 | 559 KB / 185 | 9 个，最大 32 KB |

**注意别把这张表读成"首屏变小了"**：antd 在根上被 `CimProvider` 用到，注定属于首屏，所以三块 vendor 加起来才是首屏真实成本。IAM 甚至从 538 涨到 595（+11%）—— 拆开后跨 chunk 无法共享 gzip 压缩冗余，同样的代码分文件后压缩率略降。**收益是另外两条**：① 首屏只解析必要的业务代码（RMS 的解析量从 1.47 MB 降到约 1.28 MB）；② 缓存粒度——业务发版只改页面 chunk，vendor 三块命中浏览器缓存，用户重下的量从"整个应用"变成"几十 KB"。

**验证（11 项运行时断言，全过）**

临时探针页（已删除）自驱动断言，结果写回 DOM，无头 Chrome `--dump-dom` 读取：

| 断言 | 结果 |
| --- | --- |
| 虚拟滚动 DOM 行数 | **11 行** / 数据 5000 行 ✓ |
| 虚拟视口高度 | `320px`（传入值）✓ |
| `toast.success` 出现且文案正确 | ✓ |
| confirm 弹出、确定按钮为危险态 | `ant-btn-dangerous` ✓ |
| confirm 点确定 → `resolve(true)` | ✓ |
| confirm 点取消 → `resolve(false)` | ✓ |
| `CimSpin` 环形取 `--primary` | `rgb(31,95,224)` = `#1f5fe0` ✓ |
| 真动态 `import()` + `Suspense` 落地 | 内容出现 `LAZY_OK` ✓ |
| 拆包后表头仍取 `--panel-2` | `rgb(246,248,251)` ✓ |
| 三应用 `tsc + vite build` | 全过 ✓ |

断言演进留痕：第一次 5/7（虚拟行选择器用了 `tr`，而 antd 虚拟表格的行是 `div`；`confirm.cancel` 的 promise 永远不 resolve）→ 定位到"上一个弹窗在离场动画期间仍在 DOM 里，点到了旧按钮"→ 改成按弹窗正文文案认领 → **11/11**。这类"点到了不可见的旧节点"在 E2E 里很常见，selector 必须带语义锚点而不是只靠类名。

---

### 10.5 P3 实施记录：`@cim/shell` 外壳层落地（2026-11-11）

**新增**：`platform/web/packages/shell/` 7 文件 992 行（`ConsoleShell` / `TabStrip` / `createTabStore` / `useShellTabs` / `types` / `icons` / `index`）。

**三应用改造**（每个都是 5 处改动，形状完全一致）：

| 改动 | 说明 |
| --- | --- |
| `components/Layout.tsx` | 改为薄适配层：菜单源 → `ShellNavGroup[]`（含各自的权限过滤/树展开）、`labels` 映射、`topbarExtra` 插槽、主题与登出的绑定 |
| `components/TabBar.tsx` | **删除**（296/295/257 行），实现进 `TabStrip` |
| `store/tabStore.ts` | 15 行：`createTabStore(HOME_PATH)`，对外导出不变 |
| `vite.config.ts` | 加 `@cim/shell` alias，另加 `react-router-dom` / `zustand` alias（同 antd 的跨目录解析问题） |
| `tsconfig.json` | 加 `@cim/shell`、`react-router-dom`、`zustand` 的 `paths` |

**踩到的 4 个坑**：

1. **`useShellTabs` 的返回对象每次 render 都是新的** → `tabs` 数组引用永远变 → `TabStrip` 的 effect 每次都跑 → `setIndicator` 触发 render → **无限循环**。修法：effect 依赖改「内容签名」`path + '\u0001' + label`，既区分「真的变了」也覆盖切语言（label 变 → 宽度变 → 需重测）。
2. **图标组件类型互不可赋值**：IAM `ComponentType<SVGProps>`（width 是 `string | number`）、RMS `(p:{width?:number}) => JSX.Element`、approval 两者交叉。唯一共同上界是 `any`，收窄只会逼调用方写 `as unknown as`；外壳对图标的用法只有「传两个数字」，故 `ShellIconCmp = ComponentType<any>` 并在此记录理由。
3. **副标题必须按 `undefined` 判断而非真假值**：IAM 的 `.side-desc` 在缺翻译时渲染空串占位，用 `m.desc ?` 会少一个节点。
4. **`@cim/shell` 依赖 `react-router-dom` / `zustand`**：和 antd 一样，共享包在 `platform/web` 下向上解析不到业务 `node_modules`，必须 alias + tsconfig paths 双配置（§10.3 已记过一次，这是第二次复发）。

**验证：75 项断言全过**（自驱动探针 + 无头 Chrome `--dump-dom` 读回 DOM）：

| 组 | 项数 | 覆盖 |
| --- | --- | --- |
| 外壳组件（`@cim/shell` 本身） | **31/31** | 菜单模型→DOM（19/6 条目计数、可折叠分组头 vs 静态头）、激活态、副标题渲染与缺失、顶栏插槽顺序 `role-chip>env-chip>extra>theme>user>logout`、环境灯 ok/warn、用户首字母、footer 环境、分组折叠+持久化+自动展开、侧栏塌陷+持久化、抽屉开合（`mobile-open` + `.scrim`）、主题按钮标题切换、页签计数/固定签无关闭钮/激活态/指示器（`w=100px`）、页签点击与关闭回调、右键菜单 4 项 + 固定签首项禁用 + 动作回调 |
| 真实 RMS Layout | **16/16** | 19 个导航项、3 个静态分组头、激活 `/devices`、无副标题、品牌/环境/用户块（`tester` / `tenant:t1`）、无超管徽标、6 个顶栏槽位、页签 2 个（固定签 + 当前页）、footer、侧栏提示取注入值、Outlet 渲染 |
| 真实 IAM Layout | **16/16** | 后端菜单树→6 项/2 个可折叠头、不可见菜单被跳过、副标题 6 个、`/users` 激活、超管徽标、6 槽位、页签 2 个、分组折叠后剩 3 项 + `iam-sidebar-groups` 落盘、塌陷 + `iam-sidebar-collapsed` 落盘 |
| 真实 approval Layout | **12/12** | 8 项/4 个静态头、`/todo` 激活、无外壳用户块（身份切换器复用 `.user-chip` 样式但是 `<button>`）、6 槽位、2 个页签、footer、壳高 801px（`ToastHost` 在壳外未顶坏布局） |

**为什么用「直接渲染 Layout + 假 store」而不是开真应用**：真应用要过 `ProtectedRoute` → `BootGate` → 后端 `/me`+`/permissions`，本机没有后端；而且这台机器的无头 Chrome 对 SPA 回退路径（`/`、`/index.html`）的**导航**稳定 `ERR_CONNECTION_REFUSED`（同为静态的 `/probe.html` 正常），绕不开那次导航。直接渲染 `Layout` 反而是更聚焦的验证——它的职责就是把 GROUPS/菜单树/权限映射成外壳。

**两端 assert 写错的两次留痕**：① 把 IAM 顶栏槽位当 5 个（漏了超管徽标）→ 实际 6；② approval 断言「没有 `.user-chip`」失败，因为 dev 态身份切换器复用了这个类名 → 改断 `div.user-chip`。两次都是**探针的预期写错，产品是对的**——所以断言失败时必须先看实际值再改断言，不能反过来改代码。

**产物**：RMS `index` 95.77 KB（gzip 32.10，改前 103）、IAM `index` 24.03 KB（改前 33）、approval `index` 55.13 KB；三应用 `tsc + vite build` 全过。

---



### 10.6 P4 实施记录：`@cim/data` 数据层 + 三个页面迁移（2026-11-11）

**为什么先做这个**：改造前 20 多个页面各写一遍同一段取数配方——

```ts
const [list, setList] = useState([]); const [loading, setLoading] = useState(true);
async function refresh() { setLoading(true); try { setList(await api.x()) } finally { setLoading(false) } }
useEffect(() => { const id = setTimeout(refresh, 200); return () => clearTimeout(id) }, [keyword]);
```

缺的不是行数，而是四个会真出事的语义：**竞态**（快筛时旧回包覆盖新数据，表格显示上一次筛选结果，数据看着都合法、极难发现）、**取消**（每切一次筛选留一个在途请求）、**轮询暂停**（产线大屏常年后台空转）、**错误态**（`try/finally` 里没有 `catch`，失败后 `loading` 关了但列表是空的，界面表现为「无数据」而不是「加载失败」）。

**落地形态**（`platform/web/packages/data`，4 文件 ≈ 300 行，只依赖 react）：

| 导出 | 职责 |
| --- | --- |
| `useResource(fetcher, opts)` | 竞态只认最新、deps 变化 abort 旧请求、同时最多一个在途、`hidden` 时暂停轮询且恢复即补、`keepPreviousData`、`enabled` 条件取数；**`error` 交页面决定界面，不在 hook 里弹 Toast** |
| `useDebounced(value, ms)` | 只返回滞后值。取数与渲染用**同一个**滞后值——旧实现「后端按滞后值过滤、前端按即时值再滤一遍」会闪一行空态 |
| `ApiError` / `toApiError` / `isAbortError` | 错误契约。**刻意不定义成闭合的类**：各 ap 的错误体不同（RMS/IAM 读 `{code,msg,errors}`，approval 还要兼容裸数据与 Spring 默认体），定成类就等于把业务 API 层统一了 |
| — | **不做**：请求缓存（SWR 式，hook 不认识 URL）、重试（与幂等性相关，POST 不能盲重试）、分页（`DataTable` 的受控属性，把 page/size 放进 `deps` 即可） |

**页面迁移**（RMS 首批 3 页，均为「列表 + 弹窗 CRUD」同形）：

| 页面 | 改前 | 改后 | 消失的写法 |
| --- | --- | --- | --- |
| `DeviceTypePage` | 222 行 | 264 行 | 手写 `table.data` + `modal-backdrop` 三件套 + `confirm()` + 手写防抖 |
| `BypassPage` | 178 行 | 311 行 | 同上 + `className="tag ok"` 手写状态色 |
| `GoldenPage` | 174 行 | 301 行 | 同上 + `<td>` 里的条件分支 |

行数没降反升，**这是预期内的**：多出来的是字段级错误提示、删除失败只弹提示不毁列表、语义色档、模态框的焦点/Esc/滚动锁、列显示与顺序持久化——旧实现这些**根本不存在**。真正减少的是「同类逻辑的份数」：这三页里 `loading / error / 防抖 / 确认框 / 表格空态` 从各写一遍变成各调一次。

**顺带修掉的三个缺陷**（都不是新功能）：

1. **组件内置文案的中文兜底是死的** —— 探针在真实页面里打出 `t('ui.confirm.cancel') === 'Cancel'`：RMS 的 i18n 对缺键做 humanize（取末段、首字母大写），于是 `useUiLabel` 里「返回值是否等于 key」这个判据永远不成立，`label(key, '取消')` 永远拿不到中文。表现是确认框「确定 = 删除 / 取消 = Cancel」中英混排——**读代码看不出来，只有跑起来才看得见**。
   修法：`UiLocaleProvider` 增加 `hasKey`（应用注入 `i18n.exists`），`useUiLabel` 优先用它判断是否命中；未注入时退回旧判据（向后兼容）。三个应用的 `main.tsx` 各加一行。
2. **循环 chunk 警告** —— `vendor → vendor-react → vendor`。react-router 6.4+ 把核心挪到 `@remix-run/router`，它被分到 `vendor`，而 `vendor-react` 又依赖它。把 `/@remix-run/` 并入 react 分组后警告消失（三应用同步改）。
3. **`FormGrid` 的日期按「看起来对」的格式发出去会被后端静默丢弃** —— `BypassController` 用 `Instant.parse` / `LocalDateTime.parse` 解析，两者都只认 ISO 的 `T` 分隔；而 `FormGrid` 默认口径是 `YYYY-MM-DD HH:mm:ss`（空格）。解析失败被 `catch` 成 `null`，即「生效时间填了但没生效」。为此 `FormGrid` 的 `date`/`datetime` 增加 `valueFormat`（发给后端的格式）与 `displayFormat`（给人看的格式）两个独立参数；`text` 增加字面 `placeholder`（`CHAMBER.TEMP` 这类不翻译的格式示例）。**教训：日期格式必须显式对齐后端解析器，不能靠默认值猜。**

**验证 20/20**（探针页 + 本机 8084 接口桩 + 无头 Chrome `--dump-dom`）：

| 组 | 项数 | 覆盖 |
| --- | --- | --- |
| 确认框基线 | 1 | 直接 `useConfirm()` 弹窗点确定 → `resolve(true)`（先证明机制本身可用，后面的失败才不是环境问题） |
| 机型页（真实页面） | 12 | 3 行渲染、表头取 `--panel-2`（`rgb(246,248,251)`）、搜索「D2」后 1 行**且请求真的带 `keyword=D2`**（`useDebounced`→`deps`→服务端整条链通）、弹窗 5 个字段、空提交 2 个字段错误、新建 POST body 正确 + toast、确认框危险态、取消不删（0 次 DELETE）、确定删除（`DELETE /api/v1/rms/device-types/dt2`）、取消按钮中文兜底 |
| Bypass 页 | 2 | 2 行渲染、状态标签取 `--cim-status-ok`（`rgb(13,138,85)`） |
| Golden 页 | 5 | 首次请求 500 → 错误块出现 → 点「重试」→ 2 行出现；待审行 3 个动作 / 已审行 1 个；批准 POST 落地 |

**本次「失败」全是探针写错，产品是对的**（与 P3 同样的教训）：
- `dt.deleteConfirmed` 连续失败 3 轮。加轨迹后才看清：**在无头 Chrome 的 `--virtual-time-budget` 下，antd 弹窗的离场动画不推进**，关闭后的弹窗一直留在 DOM 里且 `offsetParent !== null`，「可见性过滤」失效——第二次点到的仍是上一个已 resolve 的弹窗按钮，点了等于没点（P2 踩过同源问题）。改为**先测确定分支、再测取消分支**（同一时刻只有一个弹窗），并保留 XHR 记录来区分「没点中」与「请求失败」。这条坑对后续所有弹窗 E2E 都适用。
- `gp.errorShown` 的文案从 `Retry` 变成 `重 试`，正是缺陷 1 修好后的副产物。

**产物**：RMS `index` 96.18 KB（gzip 32.21）、IAM 24.07 KB、approval 55.18 KB；新增 `@cim/data` 后三端体积无可见变化（该包只依赖 react，被并入 `cim-ui` 块）。三应用 `tsc + vite build` 全过。

**⚠️ 一条要说清的边界**：`useResource` 的 abort 目前只做到「丢弃迟到回包」，**没有真正断掉连接**——各 ap 的 API 层（`rmsApi` 等 900 行调用）还没把 `ctx.signal` 转给 axios。要真取消，需在 API 层给取数函数加可选 `signal` 参数并逐层透传，属 API 层收敛时的事（§12-2）。

---

### 10.7 P5 实施记录：`@cim/i18n` 文案层 + 三应用适配层收薄（2026-11-11）

**为什么做这个**：三份 `lib/i18n.ts`（230 / 127 / 73 行）里约三分之二是同一段骨架——初始化选项（`useSuspense:false` / `initImmediate:false` / `parseMissingKeyHandler` / `bindI18nStore`）、整包缓存读写、`humanize`、`bootstrap`（先灌缓存再比版本）、`changeLanguage`（写偏好 + 改 `Accept-Language` + 同语言时手动 `emit` 重渲染）。三份各自演化意味着：改一条兜底规则要改三处，且只有 IAM 那份是对的。差异其实只有一处——**译文从哪来**。

**落地形态**（`platform/web/packages/i18n`，6 文件 ≈ 490 行，其中注释 ≈150 行）：

| 文件 | 职责 |
| --- | --- |
| `createI18n.ts` | 工厂：`ensureInit` / `applyBundle` / `pullRemote` / `bootstrap` / `changeLanguage` / `loadLocales` |
| `cache.ts` | 整包缓存 + 语言偏好（两套 API 用途不同，分开两个工厂；所有 `localStorage` 调用都包 `try/catch`，隐私模式与配额超限不能让界面挂掉） |
| `missing.ts` | 缺键上报：会话级去重 + 攒批 + **有界重试**（端点不存在时不能每 3s 空打一枪） |
| `humanize.ts` | 四级兜底的最后一级 |
| `types.ts` / `index.ts` | `CreateI18nOptions` / `RemoteSource` / `CimI18n` 契约与再导出 |

**适配层前后**（同构代码，差异全在配置）：

| 应用 | 改前 | 改后 | 改后长什么样 |
| --- | --- | --- | --- |
| IAM | 230 行 | 63 行 | `remote` 三个函数 + `FALLBACK_LOCALES` |
| RMS | 127 行 | 34 行 | `builtin` 两个包 + `locales` + `setAcceptLanguage` |
| approval | 73 行 | 29 行 | 同 RMS，无 `onLanguageChange`（该应用 api 层不带语言头） |

行数总量基本持平（430 → 126 + 包），**收益不在行数**：一是骨架从「三份、只有一份对」变成「一份、有断言」；二是新增了原来根本没有的能力——`builtin` 与 `remote` 可并存（远端逐键覆盖内置包），为 RMS/approval 后续接后端驱动留好了口子。

**顺带修掉的两个缺陷**（都不是新功能，且读代码看不出来）：

1. **缓存写的是远端增量，不是合并后的整包。** 原实现把服务端那段落盘。IAM 是纯远端、服务端又把中文并进了目标包，所以看不出问题；但内置包与远端一旦并存，下次启动就会丢掉「只在内置包/上一版缓存里的键」→ 一批文案退回 humanize。改为写 `i18next.getResourceBundle()` 的合并结果。**这正是「缓存必须整包」那条警告的另一半**：存整包还不够，得存**合并后**的整包。
2. **版本号乱带，一次性把整站打成 key。** 服务端 `I18nCache.version()` 是整表快照算一个号、与语言无关；前端原来只要本地有版本号就带上。于是首次切到「从没加载过的语言」→ 服务端判「版本一致」→ 回空包 → 该语言一个键都没有 → 整站 humanize。改为**只在目标语言已有本地整包时才带 `v`**。这条是写应用级探针、按真实契约（版本一致就回空包）造桩时才暴露的。

**验证 40 项**（两组探针，均无头 Chrome `--dump-dom`）：

| 组 | 项数 | 覆盖 |
| --- | --- | --- |
| 包级语义（远端源用内存桩，不需要后端） | 25 | 缓存优先（首帧就是上次语言，含内置包没有的键）、叠加顺序（远端 > 缓存 > 内置，内置不被抹掉）、首次不带 `v`、有缓存才带 `v`、空包不清内存也不清磁盘、整包落盘含三层键、humanize 兜底、缺键攒批去重且裸词不入队、目录过滤 `DISABLED`、`hasKey`/`loadedLanguages` |
| 应用级接线（真实 `LanguageSwitcher` + 真实 `lib/api` + 8081 桩） | 15 | 远端包经 api 层落到界面（`ZH-远端包`）、语言目录来自服务端且过滤了 `fr-FR`、切 en-US 后**界面文案跟着变**且不刷新页面（`boots=1`）、偏好与整包落盘、切新语言**不带 `v`**（这是缺陷 2 的回归断言）、缺键批次真的 POST 到 `/api/i18n/missing` |

**产物**：三应用 `tsc + vite build` 全过，`index` 体积均小幅下降（RMS 96.18 → 95.03 KB / gzip 31.75，IAM 24.07 → 22.46 KB，approval 55.18 → 54.53 KB），骨架进入共享 `cim-ui` 块；无循环 chunk 警告。

**⚠️ 两条要说清的边界**：

- **字典没有并入本包**。`useDict` / `EnumTag` 落在 `@cim/ui`（它要按主题上色，而 `ui` 不得反向依赖 `i18n`），数据来源是 `sys_dict` 的 `itemValue`，与 i18n 包无关——见 §6.1 的区分。三应用尚未注入字典 loader（`UiDictProvider`），字典目前只在内置兜底形态下工作。
- **RMS / approval 仍是内置包**，没切后端驱动：RMS 服务端虽已引 `cim-i18n-starter`（`sys_i18n` 表随 V2000 建好、端点也在），但库里没有本 ap 的译文行，真切过去会丢掉 1698 行译文；approval 服务端未引 starter。缺的是「译文入库」这一步数据动作（见 §6.2 表下注）。

---

### 10.8 P6 实施记录：第二批页面迁移（2026-11-11）

**选哪四页**：P4 之后 RMS 还剩一堆手写页。这批挑的是「列表 + 弹窗 + 二次确认」同形的四页（180–217 行），外加一个被配方详情抽屉共用的 `SpecEditModal`。形态相同不是偷懒——同一套写法要能同时撑住下拉筛选、表内开关、审批动作、模式单选这四种交互，才算真的可复用。

| 文件 | 改前 | 改后 | 消失的写法 |
| --- | --- | --- | --- |
| `SpecPage` | 188 | 314 | 手写 `table.data` + `.led` 开关按钮 + `confirm()` + 页顶常驻提示条 |
| `SpecEditModal` | 145 | 159 | `modal-backdrop` 三件套 + 12 个 `useState` |
| `DeviceAuthPage` | 180 | 281 | 同上 + 无防抖搜索 + 页顶错误行 |
| `ExperimentPage` | 216 | 402 | 同上 + 两处 `window.prompt` |
| `QualificationPage` | 217 | 394 | 同上 + 与表格并列的独立工具条 |

行数 **+604**，比 P4 那次（+274）更多，原因逐条讲清楚：列定义从「`<td>` 里塞条件分支」变成显式列（宽度/对齐/等宽/自定义渲染）；字段从「一个 field 一段 JSX」变成判别联合数组，且按模式动态构造；每个异步动作都有失败分支（旧代码 `await` 之后既没有 `catch` 也没有提示）。**减少的仍然是「份数」**：这五处里取数、竞态、失败态、确认框、表单网格、模态框的焦点/Esc 各只出现一次。

**顺带修掉的三处行为缺陷**（都不是新功能）：

1. **切换规格类型后，上一个类型的值仍会随 payload 发出。** 旧实现是「渲染后按类型隐藏」，state 没清：从 `TARGET`（目标值 25）切到 `RANGE`，提交时 `targetValue` 依旧是 `'25'`。现在按当前类型**构造字段数组**，提交时只取数组里仍存在的键。后端目前忽略多余字段，但这是「界面上已经没有的值被写进库」的隐患。
2. **`ExperimentPage` 用 `window.prompt` 收审批意见 / 结束原因。** 阻塞主线程、不能多行、且无法区分「点了取消」与「留了空意见」——两者都变成空串。改为带 textarea 的 `CimModal`：取消即不发请求，空意见仍可提交（与旧行为一致，但语义明确）。空串**照旧传空串**，不图省事传 `undefined`（后端区分 `null` 与 `''`）。
3. **规格页的模板/继承结果原来是一条常驻提示条。** 不会自动消失，下一次操作之前一直挂着，看起来像当前状态。改 `useToast`：3 秒消失、成功与失败分色。

**一处组件扩展**：`FormOption` 增加 `hint`。`CimSelect` 早就支持「值 + 右侧说明」两列（`DV-01` + `涂胶机`），`FormGrid` 之前没透传；`hint` 同时参与搜索命中，所以按机台名也能搜到编码。

**验证 33/33**（6 个场景：真页面 + 真 `lib/api` + 8084 契约桩 + 无头 Chrome `--dump-dom`。桩每次运行前清空请求日志——否则断言会被上一次运行的同名请求"代答"，这点在 P4 吃过亏）：

| 场景 | 项数 | 代表断言 |
| --- | --- | --- |
| `spec` | 11 | 3 行渲染；表头出现新增的「取值」；`RANGE` 行显示「范围」而非裸枚举；开关按 `aria-checked` 比对前后值，并断言 `PUT /specs/s1/enabled?enabled=<翻转值>`；toast 已启用/已停用；应用模板 `POST` body 带 `templateCode`；确认框危险态按钮文案为「删除」；**点取消 0 次 DELETE** |
| `specModal` | 3 | 弹窗 6 个字段（`TARGET` 形态）→ 把规格类型选成「范围」后变 7 个、含「下界/上界」且「目标值」消失（动态字段真的重建了） |
| `devauth` | 8 | 2 行；目标列解析出「设备:DV-01」「区域:光刻区」；搜索输入 `ALI` 后请求带 `subject=ALI`（防抖→deps→服务端整链）；空提交出字段级「必填」；只填主体→「设备/机型/区域至少指定一项」；选设备后 `POST` body `{subject:'dave',deviceId:'d1',canOperate:true}` |
| `qual` | 4 | 2 行；状态渲染成「已授予/已吊销」，且**页面上不再出现裸 `GRANTED`**；判定工具条选完两项后出 `QUALIFIED`；删除确认后 `DELETE /qualifications/q1` |
| `exp` | 5 | 3 行三种状态都已翻译；点「批准」打开的是**带 textarea 的弹窗**而不是 prompt；提交 body `{comment:'同意试产'}`；toast 已批准 |
| `expCreate` | 2 | 新建弹窗 5 个字段；空提交 4 个必填错误 |

**产物**：三应用 `tsc + vite build` 全过。RMS `index` 95.03 → 95.34 KB（gzip 31.87）——四个页面各自在懒加载块里，主包只涨了 0.3 KB；IAM 22.46、approval 54.53 不变；无循环 chunk 警告。

**⚠️ 未做的（别当成已做）**：RMS 23 个页面文件里仍有 16 个没迁，其中 `LoginPage` / `ForbiddenPage` / `NotFoundPage` / `SsoCallback` 没有列表，本不需要迁；真正待迁的 12 个里，`RecipeLibraryPage`(809 行) / `SignoffPage`(778) / `IntegrationPage`(1061) 三个大页交互形态各不相同，需要单独排期。IAM 21 页、approval 9 页未动。铁律不变：**新页面一律用 `@cim/*`**。

---

### 10.9 P7 实施记录：主数据三页 + 区域页对齐（2026-11-11）

**选哪几页**：剩下 12 个真列表页里，`Device` / `BodyTemplate` / `SpecTemplate` 三页与 P6 那批同形度最高（列表 + 弹窗 + 二次确认），但各自的「难点」不同——设备页要处理**层级下拉 + 行点开抽屉**，Body 模板要处理**不定行数的键清单 + 只读详情**，规格模板要处理**子表条目 + 按类型变形的取值单元格**。另外把 P1 的样板页 `DeviceAreaPage` 补到 `useResource`：它是唯一还在手写防抖的已迁移页面，留着会变成「样板不样板」。

| 文件 | 改前 | 改后 | 消失的写法 |
| --- | --- | --- | --- |
| `DevicePage` | 401 | 457 | 手写 `table.data` + `confirm()` + 无错误态的 `refresh` + 原生 `optgroup` |
| `DeviceAreaPage` | 284 | 275 | 手写 `refresh` + `setTimeout` 防抖 + 重复的前端二次过滤 |
| `BodyTemplatePage` | 259 | 470 | `modal-backdrop` 三件套 + **拿编辑弹窗当查看用** |
| `SpecTemplatePage` | 290 | 432 | 同上 + 与列表并列的手写详情面板 + 空 catch 的条目加载 |

行数 **1234 → 1634（+400）**，与 P4/P6 同因：列定义摊开、字段数组化、失败分支补齐、只读详情从「复用编辑弹窗」变成真的一份详情视图。减少的仍是**份数**。

**这一批改掉的四处行为缺陷**（都是跑起来才看得见，读代码看不出来）：

1. **设备搜索按 IP 搜不到，而且前端那段「兜底过滤」从来没生效过。** 列表里 IP 是一列，搜索框自然会被用来按 IP 找机台；但 `DeviceRepository.search` 的 keyword 只匹配 `code` / `name`，命中行在服务端就被丢掉，前端再按 `ip` 过滤也没有行可滤。现在把 `ip` 加进 JPQL，并在 `DeviceAdminTest` 里加了一条「按 IP 命中临时机台」的断言（用完即删，避免影响后续「列表为空」的断言）。**这是本轮唯一动到服务端的改动。**
2. **`BodyTemplatePage` 的「查看」等于给了写权限。** 旧实现点查看后打开的是**编辑弹窗**（同一个组件），只有 `rms:btemplate:view` 的人也能点保存。改成 `CimDrawer` + `CimDescriptions` + 条目表（只读），编辑另设按钮挂 `rms:btemplate:manage`。顺带把骨架 Body 从 `<textarea>` 变成 `<pre>` 只读展示——查看态不该出现可编辑的输入框。
3. **`SpecTemplatePage` 条目加载失败是静默的。** 旧 `listSpecTemplateItems(...).then(...)` 没有 catch：接口一挂，弹窗里条目为空，用户以为模板本来就没有条目，**一保存就把条目全删了**。现在失败有错误行，且加载中不渲染空行。
4. **编辑保存后，下面的查看面板还是旧条目。** 旧实现里详情面板与列表并列，`viewing` 存的是打开时的快照，编辑保存只刷新列表。现在查看改抽屉、编辑保存时若正看着这条模板则一并 `refresh()`。

**一处顺带的可用性改进**：设备归属区域从原生 `<optgroup>` 换成扁平选项（`CimSelect` 可搜索，`hint` 参与命中）。原生 select 的搜索只有「首字母跳转」，区域一多就得肉眼滚；现在按区域名、编码或工厂名都能命中。工厂本身保留为**禁用项**——后端本来就禁止把设备挂到工厂根，以前是靠「组头不可选」隐式表达，现在是显式的 `disabled`。

**验证 40/40**（10 个场景，真页面 + 真 `lib/api` + 8084 契约桩 + 无头 Chrome `--dump-dom`。桩每次 `/api/__reset` 同时**恢复初始数据**：上个场景删掉的行会「代答」下个场景的断言，P6 只清了请求日志还不够）：

| 场景 | 项数 | 代表断言 |
| --- | --- | --- |
| `device` | 5 | 2 行；区域列显示全路径「一厂 / 光刻区」；启用/停用两档语义色不同（`rgb(13,138,85)` vs `rgb(168,106,18)`）；输入 IP 后请求带 `keyword=10.20.30.42` 且只剩 1 行（**前端不再二次过滤**） |
| `deviceDelete` | 3 | 确认框打开；危险态按钮文案「删除」（来自 `okKey`）；点取消 → **0 次 DELETE** |
| `deviceDeleteOk` | 3 | 确定后 `DELETE /devices/d1`；列表剩 1 行；toast「已删除」 |
| `deviceCreate` | 6 | 7 个字段；区域下拉 3 个选项且**工厂项 `ant-select-item-option-disabled`**；空提交 3 个字段级必填；提交 body `{code:'DV-99',deviceTypeId:'t1',areaId:null,status:'ENABLED'}` |
| `devarea` | 3 | 3 行；输入「光刻」后请求带 `keyword=光刻` 且剩 1 行（滞后值同时用于取数与渲染） |
| `btpl` | 2 | 2 行；「强制/提示」两种语义色不同（`rgb(207,47,36)` vs `rgb(125,136,153)`） |
| `btplView` | 5 | 抽屉打开；5 个描述项；条目表 2 行；骨架明文可见；**抽屉里没有「保存」按钮**（只读） |
| `btplEdit` | 4 | 7 个 `.cim-field`（6 个表单字段 + 1 个键清单块）；键清单 2 行且首行 `CHAMBER.TEMP`；骨架 textarea 带明文 |
| `spectpl` | 4 | 版本列 `v3`；抽屉 3 行；RANGE 显示 `[1000,2000]`、LIST_IN 显示 `{N2,AR}`（按类型取值的渲染） |
| `spectplEdit` | 5 | 3 个条目全部载入（回归缺陷 3）；首行键 `CHAMBER.TEMP`；把首行类型改成「范围」后 min 输入 1 → 2；PUT body 首行 `{specType:'RANGE',targetValue:null}`（切过类型不再带旧值）；toast「已保存」 |

**服务端测试**：`DeviceAdminTest` 6/6 通过（`mvn -o -Dtest=DeviceAdminTest test`）。⚠️ 本机没有 Redis 时必须加 `-Dcim.notify.cluster.enabled=false`：`notifyFanoutContainer` 在上下文启动阶段就连 6379，缺它整类测试都起不来，报的却是「ApplicationContext failed」。**别关 `cim.notify.enabled`**——那会把 `NotifyPublisher` 一起关掉，`SseNotifyChannel` 注入失败，换一个更迷惑的错。

**产物**：三应用 `tsc + vite build` 全过。RMS `index` 95.34 KB（gzip 31.86）不变——四页各自在懒加载块里（`DevicePage` 15.43、`BodyTemplatePage` 7.82、`SpecTemplatePage` 7.56、`DeviceAreaPage` 3.73 KB）；IAM 与 approval 源码未动，产物不变；无循环 chunk 警告。

**⚠️ 未做的（别当成已做）**：RMS 仍剩 12 个页面文件没迁，其中 `RecipeLibraryPage`(809) / `SignoffPage`(778) / `IntegrationPage`(1061) 三个大页交互形态各不相同（抽屉套抽屉、签核轨迹、集成配置树），`EcSvPage`(359) 有 tab + KPI + 双表结构，都需要单独排期；`DashboardPage` 是看板不是列表。IAM 21 页、approval 9 页未动。铁律不变：**新页面一律用 `@cim/*`**。

---

### 10.10 P8 实施记录：中页三张（AuditLog / Compare / DeviceRecipe）（2026-11-11）

**为什么这三张一起做**：它们各自代表一种此前没覆盖过的取数形态——`AuditLogPage` 是**「汇总 + 列表」双资源且筛选要显式确认**，`ComparePage` 是**同一份数据的三个列表（左/右/批量目标）各自独立取数**，`DeviceRecipePage` 是**左树右表的主从动线**。三种形态都能用同一套 `useResource` + `DataTable` 写出来，才算这套口径在「中页」站得住。

| 文件 | 改前 | 改后 | 消失的写法 |
| --- | --- | --- | --- |
| `AuditLogPage` | 327 | 451 | 汇总与列表共用一个 `refresh()` + 筛选值直接参与请求 + 手写历史表 |
| `ComparePage` | 426 | 517 | 三份版本列表共用 `leftVersions/rightVersions/targetVersions` 三套 state + 手写日志表 + 抽屉自带 `loading` state |
| `DeviceRecipePage` | 404 | 413 | 手写递归渲染区域树（含展开态数组、路径拼接、无匹配时整棵树消失） |

**顺带补上台组件的三个缺口**（这是本轮唯一动平台包的地方，其余批次只动页面）：

1. **`Panel` 从纯容器升成「带标题栏的面板」**。各 ap 自己那份 `components/Panel.tsx` 薄壳（标题 + 副标题 + 动作区 + flush）在三个应用里各写一遍，写法还略有差别。现在 `Panel` 接 `titleKey/subKey/title/sub/actions/flush` 六个属性，应用层薄壳可以直接删。
2. **`DataTable` 加 `flat`**。嵌在 `Panel` 里的第二张表（原各页私有的 `.table-wrap`）以前会出现「框套框」——外层 `Panel` 有边框和圆角，内层表又画一层。`flat` 去掉内层边框/圆角/背景，只保留表体。
3. **`CimTree` 节点加 `labelNode` 与 `searchText`**。设备树每行要显示「编码 · 名称」两段、还要挂状态徽标，纯 `label` 字符串拼不出来；但 `ReactNode` 又无法被搜索提取文案，故另给 `searchText` 作为**搜索用的纯文本**（`labelNode` 负责好看，`searchText` 负责搜得到）。

**这一批改掉的两处行为缺陷**：

1. **`AuditLogPage` 改了下拉不点「搜索」就点「刷新」，会带错条件。** 旧实现筛选值与请求条件同一个 state：`limit` 一改立刻重查，而动作/结果/时间要等「搜索」才生效——于是「改了结果=失败，又顺手点了刷新」刷新的是**旧的**结果条件，列表看起来没反应。现在拆成 `draft`（界面上的值）与 `applied`（真正发出去的条件），`useResource` 的 `deps` 只依赖 `applied`；`limit` 属于「即时生效」的控件，改它时同步 `apply()`。
2. **`ComparePage` 快速切日志时详情会串。** 旧 `LogDetailDrawer` 自己管 `loading` 与数据，`id` 变了但旧请求没取消，慢回的旧详情会盖住新打开的。现在 `useResource(..., { deps:[id], enabled: !!id })`——抽屉没打开就不发请求，`id` 变了旧的回包被丢弃。

**验证 12 项**（真页面 + 8084 契约桩 + 无头 Chrome `--dump-dom`）：

| 场景 | 项数 | 代表断言 |
| --- | --- | --- |
| `audit` | 3 | 3 行；`/audit/summary` 与 `/audit?limit=200` 各一次；动作分布 3 条（`编辑配方 40 / 签核通过 22 / 运行比对 18`，动作码经 `rms.audit.t.*` 翻译，**页面上不出现裸 `RECIPE_UPDATED`**） |
| `compare` | 3 | 日志 2 行；`一致/差异` 两档语义色不同；KPI 4 项（总数 20 / 一致 17 / 差异 3 / 差异项 9） |
| `devrecipe` | 3 | 树渲染出「一区 → 一区-东」两级；首屏自动选中 `ETCH-01` 并展开路径；右侧 KPI 4 项 + 配方表 2 行（孤儿行带 `err` 徽标） |
| 抽屉 | 3 | 审计详情抽屉、比对差异抽屉、配方详情抽屉各 1 个，内部表均为 `is-flat` |

**产物**：RMS `index` 95.34 → 95.96 KB（gzip 31.86 → 32.14），涨的是 `Panel`/`DataTable`/`CimTree` 的新属性进了 `cim-ui` 块；三页各自懒加载（AuditLog 7.86 / Compare 9.12 / DeviceRecipe 7.22 KB）。

---

### 10.11 P9 实施记录：特型两页（Dashboard / EcSv）（2026-11-11）

**这两页「特」在哪**：`DashboardPage` 不是列表，是**七路请求的看板**；`EcSvPage` 是**两个 tab 共用一套 KPI，且两个 tab 的数据互不相干**（规格 vs 校验记录）。前面的批次都是「一张表 + 一个弹窗」，这两页验证的是 `useResource` 在**多资源聚合**与**懒挂载**两种形态下是否够用。

| 文件 | 改前 | 改后 | 关键改造 |
| --- | --- | --- | --- |
| `DashboardPage` | 244 | 305 | 七路请求合成一个 `useResource`（`Promise.allSettled` 语义保留，但**统计失败路数**并在页头提示「部分数据未取到」）；三张清单 `DataTable flat` |
| `EcSvPage` | 359 | 559 | 「两个按钮当 tab 用」→ `CimTabs`；两个 tab 各绑 `enabled`（切到校验记录才去查值）；两个弹窗 → `CimModal` + `FormGrid`；删除走 `useConfirm` |

**为什么看板要合并成一个 `useResource`**：旧实现七路各自 `useEffect`，每一路都能单独失败、单独重试，页面上却只有一个「刷新」。合并之后 `loading` 只有一档（首屏一次骨架，而不是七块各自闪），`refresh()` 一次重取全部；代价是**一路挂等于整屏进入错误态**——所以用 `allSettled` 保留部分成功，并额外把失败路数报出来，让「8 项待处理」这种数字不至于静默少算一路还看着正常。

**`EcSvPage` 的 `enabled` 是这一批的重点**：规格 tab 的 `listEcSvValues` 与校验 tab 的 `listEcSvSpecs` 互不依赖，以前一进页面两个都发。现在每个 tab 的 `useResource` 绑 `enabled: tab === 'xxx'`，实测进页面只发 2 个请求，点「校验记录」后才发第 3 个（`/ecsv/values?limit=100`）——这同时验证了 `CimTabs` 的懒挂载语义。

**一处顺带修掉的表单缺陷**：`SpecModal` 的字段以前是「按 `specType` 隐藏」，state 不清——`RANGE` 填了上下限再切到 `TARGET`，提交时 `rangeMin/rangeMax` **仍随 payload 发出**，后端照收，于是同一行规格同时带着目标值和范围。现在字段数组按当前 `specType` **重建**，提交只取仍存在的键（与 P6 的 `SpecEditModal` 同一处理）。

**验证 7 项**：

| 场景 | 项数 | 代表断言 |
| --- | --- | --- |
| `dashboard` | 4 | 7 个请求全发出；`/tool-inventory?result=DRIFT` 与 `?result=ORPHAN` **各返回各的**（契约桩必须按参数过滤，否则「两路重复同一批行」会被误判成页面画重了）；三张清单共 5 行；KPI「8 项待处理」= 各路之和 |
| `ecsv` | 3 | 首屏只发 2 个请求（`/ecsv/values` **未发**）；规格表 2 行、KPI 4 项；tab 文案「规格 / 校验记录」 |

---

### 10.12 P10 实施记录：`RecipeLibraryPage` + `RecipeDetailDrawer`（2026-11-11）

**这两处是「同一个业务对象的列表与详情」**，必须一起改：抽屉的 `versions` 由列表页传入，两边对「版本从哪来」的理解不一致，就会出现「列表已刷新、抽屉还是旧版本」。

| 文件 | 改前 | 改后 | 消失的写法 |
| --- | --- | --- | --- |
| `RecipeLibraryPage` | 809 | 894 | 四处 `.modal-backdrop` 三件套 + 手写版本抽屉 + 原生 `<input type="file">` + 手写「仅 Golden」复选框 |
| `RecipeDetailDrawer` | 1027 | 1075 | 手写 drawer + 四处 `window.confirm` + 五个区块各自的 `useEffect` 取数 + 页内常驻红条 |

**这一批改掉的三个行为缺陷**：

1. **快速切版本时，A 版本的校验结论会画到 B 版本上。** 旧实现 `parsed` 与 `validation` 是串行 `.then()` 链，中间还夹着一个 `setState`；快速连点版本下拉，两条链交错完成，最后落地的组合可能是「B 的参数 + A 的校验」。现在两个 `useResource` 并发、各自 `deps:[versionId]`，旧回包直接丢弃。
2. **校验不通过的参数行看不出来。** 旧实现把 `validation.checks` 渲染在表下方一段文字里，用户要自己把参数键对回去。现在参数表用 `rowClassName` 把命中的行标 `cim-row-warn`——**结论就落在那一行上**。
3. **页内红条把「一次性的失败」表现成「当前状态」。** 五个区块（规格/机台/变更效果/导出/签核）出错时旧实现往页顶塞一条红条，不会自己消失，下次操作前一直挂着。现在统一 `toast`。

另外 `SignoffSubmitModal` 从手写弹窗换成 `CimModal` + `FormGrid`（签核路由是 `CimChoice` 的三选一），`denull()` 把 `FormGrid` 回传的 `null` 归一成 `''`——`CimSelect` 清空给的是 `null`，后端 `CreateReq` 有几个字段是 `@NotBlank`，`null` 与 `''` 在错误文案上表现不同。

**验证 9 项**：列表 2 行、版本抽屉 1 个、抽屉内三张 `is-flat` 表（参数/步序/子配方）、参数表命中校验的行带 `cim-row-warn`、四处 `window.confirm` 已不存在（点删除走 `useConfirm` 的 antd 弹窗）。

---

### 10.13 P11 实施记录：`SignoffPage`（2026-11-11）

**为什么单独一批**：签核页是「列表 + 行内多动作 + 批量决策 + 四种弹窗 + 详情抽屉」的复合体，`778` 行里大半是弹窗。它是本轮唯一需要**受控多选**的页面。

| 文件 | 改前 | 改后 | 关键改造 |
| --- | --- | --- | --- |
| `SignoffPage` | 778 | 975 | 自维护 `selected: Set<string>` → `selectedKeys` / `onSelectionChange` / `selectable`；批量条独立成 `Panel` + `Toolbar`；四个弹窗全部 `CimModal`；详情抽屉 `useResource` + `CimDescriptions` |

**`selectable` 这条约束是有业务含义的**：只有 `PENDING` 的行能勾选批量决策——旧实现勾得上但提交时后端逐条驳回，用户看到「批量结果」里一半失败还以为系统出问题。现在不可勾的行连复选框都不出现。

**限时放行的时间格式**：`TempAllowModal` 用 `kind:'datetime'` + `valueFormat:'YYYY-MM-DDTHH:mm'`。后端 `Instant.parse` 只认 ISO 的 `T` 分隔，而 `FormGrid` 默认口径是空格分隔（见 §10.6 那条坑），必须显式指定，否则「填了生效时间但没生效」。

**刻意没换的一处**：操作时间线仍是页内私有 `.timeline` 样式，**没有**换 `CimSteps`。`CimSteps` 的语义是「current 之前的步骤都算已完成」，而签核轨迹里的驳回、加签、限时放行是**并列发生过的事件**，不是一条单向进度；硬套会让「已驳回」显示成「已完成 3/5」。这是「组件不该为了统一而被误用」的例子。

**验证 6 项**：列表 2 行；`待审批` 行有「通过/拒绝/限时放行」三个动作、`已通过` 行只剩「详情」；`none` 状态不显示限时放行徽标而 `ACTIVE` 显示「放行中」；点「详情」抽屉内参数差异 3 行 + 时间线 2 条。

---

### 10.14 P12 实施记录：`IntegrationPage` + `BatchOpsModal`（2026-11-11）

**这是最大的一页（1061 行）且是唯一改后明显变长的一页**：七个面板（Hold / 报警 / PPID 映射 / 下发任务 / GEM 事件 / 机台清单 / 联调）+ 两个批量弹窗 + 一套下发阶段机。

| 文件 | 改前 | 改后 | 关键改造 |
| --- | --- | --- | --- |
| `IntegrationPage` | 1061 | 1569 | 基础字典（机台/机型/配方）**顶层取一次下发给七个面板**；`holds`/`alarms` 各自 `keepPreviousData`；`window.prompt` → `ReasonModal`；七个面板全部 `Panel` + `FormGrid` + `DataTable flat` |
| `BatchOpsModal` | 244 | 324 | 两个批量弹窗 → `CimModal`；三组勾选清单 → `CimSelect multiple`；批量结果 → `DataTable flat` |

**为什么变长还要做**：1569 行里约 400 行是**列定义与字段数组**（声明式，改一个字段不用翻三处），另外约 100 行是新补的失败分支。真正减少的是「同类逻辑的份数」——七个面板以前各自 `useState` + `useEffect` + 手写 `<table>`，现在没有一处手写表。

**修掉的缺陷**：**七个面板各查一次基础字典**。旧实现每个面板自己 `listDevices()` / `listDeviceTypes()` / `listRecipes()`，一次进页面同一批字典被查了 5 遍（实测请求日志确实 15 条，现在 10 条）。现在顶层一次 `useResource` 下发给面板——面板之间**共享同一份选项**，也顺带消掉了「A 面板刚新建的配方，B 面板下拉里没有」的不一致。

**`window.prompt` → `ReasonModal`** 的理由与 P6 一致：prompt 阻塞主线程、不能多行、且「点取消」与「留空原因」都变成 `''`。Hold 解除与强制原因都要留痕，必须能区分**取消**（不发请求）与**空原因**（后端拒绝）。

**保留的两处领域逻辑**（不属组件层职责）：下发阶段机 `nextStage` / `stageTone`（`QUEUED → GRANTED → SENT_TO_TOOL → TOOL_ACKED → VERIFIED`，`FAILED` 为终态）原样保留；`ToolRecipeMap` 的「机台级 / 腔体级」映射维度切换保留。

**验证 14 项**：进页面 10 个请求（字典各 1 次而非 5 次）；七个面板标题全部渲染；Hold 1 行 + 报警 1 行 + 映射 1 行 + 下发 2 行 + 事件 1 行 + 清单 3 行；点「解除 Hold」弹出**带 textarea 的原因弹窗**（`modals=1`，不是浏览器 prompt）；`VERIFIED` 与 `FAILED` 两档阶段徽标语义色不同。

---

### 10.15 P13 实施记录：两个页面级取数组件（`ChamberPanel` / `DeviceDetailDrawer`）（2026-11-11）

**为什么在「页面都迁完了」之后还有一批**：这两个文件不是路由页，但它们是**页面级的数据 UI**——机台详情抽屉挂在 `DevicePage` 上，腔体面板挂在抽屉里，两者都手写 `useEffect` + 手写 `<table>` + `window.confirm` + 原生 `<select>`。留着它们，「RMS 已全量迁移」这句话就是假的：从设备台账点进一台机，看到的仍是旧写法。

**这是本轮唯一一批行数下降的**：

| 文件 | 改前 | 改后 | 消失的写法 |
| --- | --- | --- | --- |
| `ChamberPanel` | 173 | 162 | 手写 `load()` + 三个 `useState` 字段 + 手写 `<table class="data">` + `window.confirm` + 页内红条 |
| `DeviceDetailDrawer` | 319 | 295 | 手写 `.drawer-backdrop` + 三处独立 `useEffect` + 两个原生 `<select>` + 手写表 + `window.confirm` |

**为什么这两个能减行而页面都是加行**：页面加行是因为「列定义摊开 + 字段数组化 + 失败分支」这三件事在旧代码里是**没有**的（旧代码要么静默失败，要么用极简写法糊过去）；而这两个组件旧的写法本身已经比较紧凑（`ChamberPanel` 里字段直接写着 `<input>`），换成 `FormGrid` 字段数组只是把同样多的信息换成声明式，同时删掉了 `busy` 之外的三个中间 state，故净减。

**修掉的一处误导文案**：腔体面板必填校验失败时的提示是「**请先选择机台**并填写腔体编码与名称」——但这个面板**根本没有机台选择器**（它就是「在哪台机上点开就维护哪台机」），那句话是从更早的「独立腔体管理页」时代留下来的。现在改成「腔体编码与名称不能为空」，并且错误挂在**字段上**（`errors`），不再是一句笼统的红字。

**一处实现细节**：`DataTable` 的 `rowKey` 签名是 `(row) => string`，**不收 index**。给孤儿行（`recipeId` 为空）造键时不能写 `(r, i) => ...`，要用 `orphan:${ppidOnTool}:${code}` 这种内容键——同一台机上两条孤儿记录可能共用 PPID，故把配方名也带上。

**验证 8 项**：设备台账 3 行；点行打开抽屉（`drawers=1`）；抽屉内 3 个面板（机台腔体 / 绑定配方到本机台 / 装载的配方）；抽屉打开后只补发 3 个请求（设备配方 + 配方选项 + 腔体），不重复查机型/区域（由外层透传）；装载表 2 行，孤儿行带 `err` 徽标；空提交「新增腔体」出 2 条字段级必填、**0 次 POST**；解绑走 `useConfirm`。

---

### 10.16 P14 实施记录：IAM 首批五页（审计 / 锁定 / 会话 / 角色组 / 准入）（2026-11-11）

**为什么 IAM 值得单独一批而不是「顺手迁」**：IAM 是控制面，它的页面几乎全是「切筛选看最新」——审计按类型筛、会话看在线、锁定看当前被锁。这类页面**最容易被慢回包盖掉新结果**，而肉眼看不出（数据都合法）。所以 IAM 的第一批不追求覆盖面，先把 `useResource` 的四个语义（竞态 / 取消 / 去重 / 可见性轮询）落到最典型的五个列表上。

**先补的一处基建**：`lib/api.ts` 的 `get` / `rootGet` 原本没有 `signal` 入参。不给的话 `useResource` 的 abort 只是摆设——`deps` 变化时它调 `controller.abort()`，但 axios 收不到，旧请求照样跑完、照样占连接。这一批顺手把 `signal` 透到 axios config，两个实例（`/api/v1` 与无前缀的平台端点）都覆盖。

**五页的改动与实测**：

| 页面 | 行数 | 关键改动 | 实测证据 |
| --- | --- | --- | --- |
| `AuditPage` | 143→196 | 手写表 + 空态 + 错误条 → `DataTable`；类型/条数两处筛选进 `deps` | 切类型发 `type=LOGIN_SUCCESS`；切条数发 `limit=500` |
| `LockoutsPage` | 130→150 | 解锁按钮**逐行锁**（只禁当前行） | 点解锁发 `DELETE /admin/lockouts/bob` 后刷新 |
| `SessionsPage` | 196→219 | `window.confirm` → `useConfirm`（danger + 用户名插值） | 确认后发 `DELETE /admin/sessions/u1` 后刷新 |
| `RolesPage` | 109→106 | 角色组标签 + 人数角标（`CimTag` 不收 `title`，悬停提示包一层 `span`） | 2 组渲染，空角色组显示占位文案 |
| `AdmissionsPage` | 198→240 | **拆 `draft` / `applied`** | 「填 zoe → 查询 → 授予」POST 体为 `{"userId":"zoe"}` |

**`info` 档怎么落**：`auditTone()` 返回 4 档（ok/warn/err/info），平台语义只有 5 档（ok/warn/err/run/idle）。`info` 一律映射到 `run`（蓝）——用 `idle`（灰）表达「常规事件」语义是反的，灰被读成「无状态」。

**`AdmissionsPage` 的真缺陷**：原实现 `query()` 读的是输入框里的 `userId`，也就是「表格显示的是 A 的用户、写操作却发给 B」。截图上看不出来（表格里角色都在），只有点了授予才会把角色授错人。现在表格与写操作一律读 `applied`，草稿只影响输入框。

**验证 11 场景**：五页静态渲染 + 切换筛选 + 解锁 + 强制下线 + 准入授予/撤销/换人查询，**0 未捕获异常**；请求序列逐条核对（含 DELETE 后的刷新、POST 体、筛选参数）。

---

### 10.17 P15 实施记录：IAM 第二批六页（看板 / 设置 / 应用 / 组织授权 / 权限点 / 个人资料）（2026-11-11）

这批的共同点是**读多写少 + 表单**，所以重点从「表格」转到三处语义：加载与失败的分离、写动作的反馈分档、表单控件的默认宽度。

**逐页**：

| 页面 | 行数 | 关键改动 |
| --- | --- | --- |
| `DashboardPage` | 319→386 | 双视角各自 `useResource`；最近审计 + 个人准入矩阵 → `DataTable flat`；KPI 与 `dl.meta` 保留 |
| `SettingsPage` | 197→244 | 只读六组参数 + 一个同步动作；同步结果从「按钮旁一行小字」改 `toast` 分档；状态标签全换 `CimTag` |
| `AppMgmtPage` | 220→232 | 注册表单 → `FormGrid`（3 列，含 `number`）；停用确认 → `useConfirm(danger)`；启停逐行锁 |
| `OrgGrantsPage` | 314→341 | 三份字典合成**一个** `useResource`（并发）；受影响人数单独一个 `enabled` 绑 `orgId` |
| `PermissionsAdminPage` | 352→383 | 列表与菜单树各一个 `useResource`；菜单树失败**不算**页面错误（保留按 module 分组的降级） |
| `ProfilePage` | 181→204 | 三个口令框 → `CimInput` + `status=error` 标不一致；orgs 标签 → `CimTag` |

**看板为什么保留 `dl.meta` 与自绘 KPI**：`CimDescriptions` 是 antd Descriptions，行高比 `dl.meta` 大一圈——设置页 6 组参数原本一屏读完，换过去要滚动。迁移的口径是「取数与交互走组件层」，不是「把每个视觉细节都换成 antd」；`dl.meta` 是纯展示，没有状态、没有取数，换它只损失密度。

**组织授权为什么必须合成一个请求**：拆成三个 `useResource` 会得到这样的中间态——表格先画出来（授权行已到），下拉还是空的（组织/应用未到），于是「当前选中值」在下拉里找不见，antd 会显示原始值。合成一个 `Promise.all` 之后，三者同进同出。**受影响人数**则相反，必须单独拆：它依赖 `orgId`，用 `enabled: !!orgId` 绑住，没选组织就不发请求。

**`CimInput` 补 `autoComplete`**（本批唯一的台组件改动）：改密/登录必须显式给 `current-password` / `new-password`。不给的话密码管理器分不清「旧口令」与「设置新口令」，会把新口令填进旧口令框，表现为「提示旧口令错误」——这类问题只在真机上出现，构建与类型检查都发现不了。

**验证 24 场景**：P14 的 11 个 + 本批 13 个（含停用发 `PUT body {"status":"DISABLED"}`、注册发 `POST body {"appCode":"new-ap",...}`、选中组织才发 `/admin/orgs/o3/users`、权限搜索 3→1 条），**0 未捕获异常**。

---

### 10.18 P16a 实施记录：用户页与组织页（含手写树 → `CimTree`）（2026-11-11）

**`UsersPage`（660→约 700）**：三个值得说的点。

1. **「归属」面板的取数时机**：原实现在 `openOrgs()` 里 `await` 取当前组织，面板先画出来是空的、数据到了再勾上——中间态会闪一下「一个都没选」。改成 `useResource` + `enabled: panel === 'orgs'` 之后，面板打开即进入 loading，回包直接决定勾选态。
2. **服务端回包 → 可编辑副本**：勾选态是用户可改的本地 state，服务端只提供初值。这里用一条 `useEffect` 依赖「回包 + 面板标识」落地，属于「外部数据落到可编辑副本」这个模式的最小写法；不要在 `render` 里派生，否则用户取消勾选会被立刻重置。
3. **`<datalist>` → `CimSelect`**：原来挂人输入用 `datalist` 提示用户 id。Safari 不支持 `datalist`，且它只能按 id 前缀匹配、搜不到姓名。换成可选可搜的下拉后，用户按姓名也能找到人。

**`OrgPage`（576→约 560）**：手写递归树换 `CimTree`。

| 消失的写法 | 替代 |
| --- | --- |
| 30 行 `renderTree(list, depth)` + `paddingLeft: 8 + depth * 17` | `CimTree` 自带层级缩进与连线（`showLine`） |
| 自维护 `Set<string>` 展开态 + `toggle()` | `expandedKeys` / `onExpand` 受控 |
| `.tree-row` / `.tree-toggle` / `.tree-row.on` 三段私有 CSS | 选中态由 antd 的 `selectedKeys` 承担（保留 `.org-tree-node` 一条 inline-flex） |

`labelNode` 与 `searchText` **必须成对给**：节点标题是「名称 + 编码 + 类型/AD/停用标签」的 ReactNode，而过滤函数只能读字符串，`searchText` 就是给它准备的（写成 `名称 编码`）。只给 `labelNode` 的话，搜索会漏掉整棵树。

**首屏展开只做一次**：`seeded` ref 守住第一批数据到达这一刻，之后 `bundleRes.refresh()` 不会把用户折叠好的树重新全展开。这与 RMS `DeviceRecipePage` 的做法一致。

**顺手修的一处**：右侧表单的灌值原本依赖 `[selected, nodes.length]`——节点数不变但内容变了（改名后刷新）时不会重新灌值，表现为「保存后输入框还显示旧名字」。改为依赖 `selectedNode` 本身。

**验证 7 场景**：用户表 3 行；点「组织归属」才发 `/admin/users/u1/orgs`（未打开不发）；点「档案」不发额外请求（用行数据）；停用发 `PUT .../status body {"enabled":false}` 后刷新；组织树 3 节点；点树节点才发 `/admin/orgs/o2/users`；「新建节点」展开表单。

---

### 10.19 P16b 实施记录：菜单页（手写树 → `CimTree`、条件字段 `FormGrid`）（2026-11-11）

**`MenusAdminPage`（571 → 约 500）**：三个迁移点，每个都有具体理由。

1. **手写 `TreeRow` → `CimTree`**：原来的递归组件自带 `expanded: Set<string>`、`paddingLeft: 12 + depth * 16` 和 `tree-toggle` 三段样式；换掉后展开态交给 `expandedKeys`/`onExpand`，层级缩进与连线交给 `showLine`。节点标题是「名称 + 类型/停用徽标」，用 `labelNode`；同时**必须**给 `searchText`（`名称 + i18n 码 + 路由`），否则 `CimTree` 的过滤函数读不到 ReactNode 里的文字，会漏整棵子树。
2. **9 个原生控件 → `FormGrid` 条件字段数组**：字段随 `type` 变——目录/菜单有路由，菜单独有组件/图标/可见，按钮必填权限码。写法是按 `type` **重建字段数组**，而不是「把所有字段渲染出来再隐藏」：后者会把上一个类型残留的值一起提交（`SpecEditModal` 踩过同一个坑，见 §10.8）。
3. **校验下沉到字段**：原来整页一条 `err` 字符串（文案键为空时甚至把「文案键」这个标签本身当错误提示）。现在用 `errors={{ i18nCode, permCode }}`，错在哪个字段就红在哪一行。

**「上级」候选必须排除自身与全部后代**：把节点挂到自己的子孙下会成环，服务端建树时会死循环。原实现只排除了自己，没有排除后代。前端比后端更容易知道该排除谁（树就在手上），这里用 `findNode` + `collectIds` 求差集。

**`selected` 随树刷新同步**：更新走「原节点 + 本次编辑」整体提交（保留租户/审计列）。若 `selected` 停留在选中那一刻的旧对象，重取回来后提交会把 `updatedAt` 等列写回旧值——加一条 `setSelected(prev => flat.find(...)?.menu ?? prev)` 即可。

**台组件一处修正**：`FormGrid` 的 `switch` 分支直接把 `<Switch>` 放进 `.cim-field`。`.cim-field` 是竖向 flex，子项默认 `align-items: stretch`，开关（inline-flex、宽度靠内容）被拉成整行，看起来像一条蓝色横条。在 `components.css` 补 `.cim-field > .ant-switch { align-self: flex-start }` —— 这是组件层的问题，不该由每个页面自己包一层。

**验证 8 场景 22 项断言**：树 3 个可见节点（`m4` 按钮挂在未展开的 `m3` 下）；点「菜单管理」后表单回填 `i18nCode=iam.menu.menus` / `path=/menus` / `permCode=iam:menu:list`，可见开关为开；切「类型 = 目录」后组件/可见消失、路由保留（切前 `{path:true,component:true,visible:true}` → 切后 `{path:true,component:false,visible:false}`）；「上级」下拉只有 2 项且不含自身与子节点；保存发 `PUT /sys/menus` body 带 `id:"m3"` 全字段；新建根节点发 `POST` body `parentId:null`；空文案键点保存**不发请求**且出现「必填」；删除走确认框后 `DELETE /sys/menus/m3` 并重新拉树。

---

### 10.20 P16c 实施记录：角色页（列表 → `DataTable`、三份资源拆开）（2026-11-11）

**`RolesAdminPage`（653 → 约 560）**。

**角色列表 → `DataTable(flat)`**：原来是 `.tree-row` 手写行。换表后 `loading` / `error` / `onRetry` / 空态都来自表格，行点击选中用 `onRowClick`，选中高亮**直接用 antd 的 `ant-table-row-selected` 类名**（`rowClassName` 返回它）——不为一个高亮色新增全局样式。

**三份数据拆三个 `useResource`**：

| 资源 | deps / enabled | 理由 |
| --- | --- | --- |
| 角色分页 | `enabled: canRead` | 页面主体 |
| 授权目录（权限点 + 菜单树） | `enabled: canRead`，两请求 `Promise.all` 合成一个 `Bundle` | 树画好了按钮码没到会渲染成「未注册」，必须同批到达 |
| 该角色的两张授权表 | `deps: [selectedId]`、`enabled: !!selectedId` | 没选角色就不该发；换角色立刻重取 |

授权目录与角色列表**分开取**是原有设计（只读角色可能没有 `sys:permission:list`），迁移后进一步收紧：目录 403 只在授权区显示内联提示，角色列表照常可用——区域降级，不是整页失败。

**回包 → 可编辑 Set**：勾选态是本地可改的 `Set<string>`，服务端只给初值，用一条 `useEffect([grantsRes.data, selectedId])` 落地。保存时**顺序写两张表**（`sys_role_perm` 与 `sys_role_menu` 无跨表事务），失败的那张写进提示、成功的那个不回滚——覆盖写可重试，重按一次即可补齐。

**`.tabs` → `CimTabs`**：原 tab 上挂着「已授权权限数/总数 · 已授权菜单数/总数」两段比例，而 `CimTabs` 的 `badge` 只吃数字。折中：tab 上只留权限数徽标，完整比例移到面板副标题（读得更清楚，也不用给组件加 `labelNode`）。

**验证 8 场景 26 项断言**：3 行角色 + 超管/停用徽标；点「审计员」后编码 `IAM_AUDITOR` 且只读、tab 出现「授权 1」、行高亮、发 `GET /sys/roles/r2/{permissions,menus}`；新建只有「基本信息」一个 tab；改名保存发 `PUT /sys/roles` body 带 `id:"r2"`；空编码点保存不发请求且字段报「必填」；「保存授权」连发 `PUT .../permissions body ["p3"]` 与 `PUT .../menus body ["m1"]`；授权区搜索 `sys:` 后行数 9 → 2；删除走确认框 → `DELETE /sys/roles/r2` → 回空态。

---

### 10.21 P16d 实施记录：多语言页（手写 table + pager → `DataTable`、内联表单 → `CimModal`）（2026-11-11）

**`I18nAdminPage`（762 → 约 650）**，本批最大的一页。

**`loadAll()` 三合一 → 三个 `useResource`**：原来每次改筛选（语言/模块）都要把语言目录、译文、缺失键一起重取。拆开后改筛选只重取译文，语言目录与缺失键不跟着刷——三者的变化频率本来就不一样。

**关键词改 `useDebounced(350ms)` 进 deps**：原实现只在回车时生效，且取数用的是「已提交的 keyword」而输入框显示「即时 keyword」，两套值。现在取数与渲染用同一个滞后值（`useDebounced` 的存在理由，见 `@cim/data` 文件头）。

**模块候选只增不减**：`modules` 原由「当前 `messages`」推导，选中某模块后结果里只剩那一个模块，下拉就自我坍缩成单项。改成 `useRef` 累积见过的模块名（不额外发请求）。

**两张表 → `DataTable`**：语言目录（行点击筛选、`ant-table-row-selected` 高亮）与译文表。译文表的客户端分页交给 `DataTable` 的受控 `pagination`（`rows` 传当前页切片、`total` 传真总数），手写的 `.pager` 与「第 n / m 页」拼接删除。载入失败走表格自带的 `error` + `onRetry`，不再整页一条红条。

**两张内联表单 → `CimModal` + `FormGrid`**：译文表 50 行时，页面底部的内联编辑表单要滚很久才看得见；语言目录的内联表单则夹在表格下面。两者都是「编辑一个实体」，弹窗更合适，也顺手统一了「取消/保存」的位置。译文内容用 `span: 2` 占满整行。

**修一处重复 id**：工具栏的模块下拉与弹窗里「模块」字段的 `id` 都是 `f-module`（`FormGrid` 按 `f-<key>` 生成）。重复 id 只在不缺元素时才暴露——`document.getElementById` 会拿到先出现的那个。工具栏那个改成 `i18n-module`。

**验证 8 场景 24 项断言**：语言 3 行 / 译文 5 行 / 缺失徽标「缺失 2 条」；点 `zh-CN` 行发 `?localeCode=zh-CN` 且 3 行；搜索框输入 `menu` 后（约 350ms 防抖）发 `?keyword=menu` 且 3 行；模块下拉选项 `[common, iam]`，选 `common` 发 `?module=common` 且 1 行；编辑弹窗回填 `iam.menu.menus`、译文框 `span 2`、按钮「取 消 / 保 存」，保存发 `POST` body 带 `id:"im1"` 后重取三份；新增语言发 `POST /locales` body `{"code":"ja-JP",...}`；行内删除 `en-US` 走确认框 → `DELETE /locales/lc2`；展开缺失后两块 chip，清空发 `DELETE /admin/i18n/missing`。

### 10.22 P17 实施记录：审计 / 已办 / 我发起 / 工作台（approval 首批）（2026-11-11）

**approval 的契约与前两个应用不同**，所以这一批先是契约层改动：成功响应是 `Result` 信封 `{code,msg,data}`（拦截器已解包）；身份走**查询参数** `userId/tenantId/roles`；写操作的 `actor` 放 **body**，只有 urge/withdraw 放 query。

**`api.ts` 补 `RequestOptions.signal`（16 个读接口 + 3 个分页接口）**：`apiGet` 原来不接 `signal`，`useResource` 的 abort 就只是「丢弃回包」而不是断连接——切筛选时旧请求仍在跑，浏览器 6 并发很快被打满。这是「用了 `useResource` 就自动有取消」的一个反例：**取数函数不透传 signal，取消就是假的**。

**`AuditPage`：草稿值 / 已提交值分离**。输入框是草稿，取数只认回车或点「查询」后的值，`enabled: !!applied` 保证未查询时**一个请求都不发**。哈希链校验改 `useMemo` 派生（原实现两次 `setState` 存校验结果，回包慢时会出现「有数据但没结论」的中间态）。

**`DonePage`：全量取回 + 本地分页**。原来走 `/tasks/done/page` 服务端分 10 条、再在**当前页**做关键字过滤——第 3 页的单号永远搜不到，界面显示「没有」而不是「没在这一页」。改为 `listDone()` 全量 + `DataTable` 的受控 `search`/`pagination` 作用在全集上；改关键字与改每页条数时 `setPage(1)`。

**`InitiatedPage`**：`window.confirm` → `useConfirm({ danger: true, okKey: 'init.withdraw' })`；`toast(msg, kind)` → `toast.success/error`；逐行 `busyId` 锁避免连点重复撤回。

**`DashboardPage`：六路合成一个资源 + `Promise.allSettled`**。原来 `Promise.all` + `try/catch` 把「没取到」和「真没有」混成 0，接口挂一项就整块 KPI 全 0。现在单路失败只让那一格显示 `—` 并提示「其中 n / 6 项数据未取到」，全挂才抛错。KPI 卡与纯 CSS 趋势图**刻意保留**（它们是这一页的视觉主体，不是通用组件）。

**语义色只有 5 档**：`info` 是第 6 色，`ACTIVE`/`CALLBACK_SENT` 等一律映射到 `run`（`@cim/theme/status.ts` 只有那一套键）。

---

### 10.23 P18 实施记录：回调页 + 待办页（三表合一 / 勾选交给 `DataTable`）（2026-11-11）

**`CallbacksPage`：一份 `Bundle{regs,outbox,stats}` 一个资源**。三份数据同一屏、同一刷新时机，拆三个 `useResource` 只会让「刷新」变成三次点击；`stats` 是锦上添花，用 `.catch(() => null)` 让它失败不影响另两块。三字段注册表单 → `FormGrid(columns={3})` + 字段级 `errors`（原实现把后端错误塞进页面顶部一条红条，用户得自己找是哪个字段）。G2 覆盖确认从手写 modal → `CimModal`；两张表 → `DataTable flat`。

**`TodoPage`：手写 checkbox 列 → `DataTable` 的 `selectedKeys`/`onSelectionChange`/`selectable`**。顺手修一个会「通过 0 条」的缺陷：**刷新后必须清空勾选**——任务可能已经不在了，留着旧 key 会让「批量通过 3 条」实际通过 0 条还报成功。

**四个弹窗（委派 / 回退 / 加签 / 改派）→ `CimModal` + `FormGrid`**，`CompleteModal` 保留自有组件（它被详情弹窗复用）。`ReturnModal` 用 `useResource(({signal}) => getReturnTargets(taskId, {signal}))` 取节点候选；**字段按 `form.mode` 重建数组**，`specified` 只在「退到指定节点」时进数组——原实现是渲染后隐藏，上一分支选中的节点仍会随 payload 发出。

---

### 10.24 P19 实施记录：流程模板 + 设计器骨架（2026-11-11）

**`DefinitionsPage`**：列表 → `DataTable flat`；「同 key 最新版本」改 `useMemo` 派生（原来每次 render 重建 Map）；`StartModal` → `CimModal width={720}` + `FormGrid` + 动态表单行（保留原 `field-row`）。

**修发起弹窗的自激请求循环**：角色节点解析原来把「每个 render 都新建的 `latestByKey` Map」放进 effect 依赖 → 渲染一次发一次 XML 请求，回包 `setState` 又触发下一轮。改为只依赖稳定 id（`defId = useMemo(...)`）。**探针证据**：修复后发起弹窗的 XML 请求恰好 1 次。

**修草稿串台**：`loadDraft()` 原来遍历 localStorage 取第一个 `approval.draft.v1:*` 槽——两个流程都有草稿时，打开 A 会加载到 B 的内容并把 `processKey` 也切到 B。改为按 key 精确读槽（旧单槽只在 `d.processKey === processKey` 时采用）。

**`DesignerPage` 只迁骨架**：页头 → `PageHead`（key/name 输入与四个按钮进 `actions`），XML 查看弹窗 → `CimModal width={900}`，`toast(...)` → `useToast`。调色板 / SVG 画布 / 节点属性面板**刻意保留**——拖拽命中、连线路由、条件字段联动都是域内逻辑，套进通用组件只会两头别扭。同时修掉「复制成功提示先于实际复制」：原代码先 `toast('已复制')` 再 `writeText`，剪贴板被拒时也报成功。

---

### 10.25 P20 实施记录：三个共享弹窗 + 企微回调页（旧 toast/Modal 整体退场）（2026-11-11）

**`DetailModal`（533 行）五段重排**：基本信息 → `CimDescriptions`(3 列)、审批内容 → 按 `group` 分组的 `CimDescriptions`(2 列，`textarea`/长文本 `span: 2`)、当前待办与附件 → `DataTable flat`、审批历史**保留自定义时间线**（哈希链的 `#seq hash…` 是这一块的核心信息，做成普通表格反而丢重点）。无 schema 时回退 `CimInfoTable`。

**取数换 `useResource`，并改掉「失败就关窗」**：原来 `catch { toast; onClose() }` —— 关掉弹窗等于把错误一起关掉，用户既看不到原因也没有可操作的东西。现在错误留在窗内，给原因 + 「刷新」重试。

**`ResubmitModal` 用 `CimField` 而不是 `FormGrid`**：schema 里的标签是**字面文案**（「合同金额」），不是 i18n 键；`FormGrid` 的 `labelKey` 缺键时回退成字段 **key**，会把「金额」渲染成 `amount`。`CimField` 支持 `label: ReactNode`，正好是「半自定义表单」那一层。

**`initial` 入参去掉一次重复取数**：详情弹窗已经拿着 `ProcessDetailView` 了，重提弹窗再自己取一遍只是多一个失败点。传了 `initial` 就走 `enabled: !initial` 不发请求——**探针证据**：详情内打开重提，resubmit 之前的 detail 请求从 2 次降到 1 次（行内入口打开时仍为 1 次，行为不变）。

**`CompleteModal`**：`CimChoice`(radio) + `CimInput rows={3}`，驳回时空意见给 `toast.warning`，`okDanger` 随结论切换成红色。

**`WeComCallbackPage`**：`Page` + `EmptyState` + `CimButton` 收口，居中状态卡改用 `.wecom-*` 小样式块（不再内联 `style`），并清掉卸载后的跳转定时器。

**删掉旧三件**：`components/Modal.tsx`、`components/ToastHost.tsx`、`store/toastStore.ts`。最后一个使用者 `NotificationBell`（SSE 通知铃）改用 `useToast`——至此 approval 前端只剩 `@cim/*` 一套消息与弹窗，`Layout` 里也不再挂 `ToastHost`。

**验证 8 场景**：详情五段（描述项 8 项 / 内嵌表 2 张 / 时间线 2 条 / 页脚 5 个按钮）；详情内直达通过 → `POST /tasks/dt001/complete` body `{"outcome":"APPROVE","comment":"","actor":"alice"}` 后关窗并刷列表；详情内撤回 → 确认框 → `POST /withdraw?actor=alice`；详情内上传附件 → `POST /attachments/upload` 后附件表 1 → 2 行；详情内重提 → 改「事由」后 `POST /resubmit` body 带新值；行内重提（独立弹窗）同样核对；企微回调页合法令牌 → 身份落 `bob`，非法令牌 → 失败态 + 返回出口。

**探针两坑（本轮新增）**：① 同名按钮可能同时存在于列表行与弹窗里（「修改并重新提交」行内有一个、详情页脚有一个），按文案全局找会点到行内那个，**必须限定 `root`**；② 弹窗叠弹窗时 `.ant-modal` 有多个，取「最后一层」用 `querySelectorAll` 的末元素，`querySelector` 只会拿到详情那层。

---

**迁移收尾结论（P0–P20，2026-11-11）**

- **RMS 页面 19/19 迁移完毕**：23 个 `pages/*.tsx` 里 19 个已用 `useResource`；剩余 4 个是 `LoginPage` / `SsoCallback` / `ForbiddenPage` / `NotFoundPage`——没有列表也没有表单骨架，本不需要迁。
- **页面级取数组件 5/5**：`RecipeDetailDrawer` / `DeviceDetailDrawer` / `BatchOpsModal` / `ChamberPanel` / `DiffTable`。
- **刻意没动的**：`NotificationBell`（180 行）。它是**外壳 chrome**，不用 `Panel`/`DataTable`/`CimModal` 任何一个页面原语；它的取数是「30s 轮询未读数 + SSE 事件触发回拉」，`useResource` 的 `pollInterval` 能覆盖轮询那一半，但另一半是 SSE 回调里的命令式 `poll()`，混进来会让「通知通道」与「组件层迁移」两件事互相牵扯。留待通知能力单独排期。
- **IAM 16/16 页迁移完毕（P14–P16d）**：`Audit` / `Lockouts` / `Sessions` / `Roles` / `Admissions` / `Dashboard` / `Settings` / `AppMgmt` / `OrgGrants` / `PermissionsAdmin` / `Profile` / `Users` / `Org` / `MenusAdmin` / `RolesAdmin` / `I18nAdmin`。后三页（配置型重页）各带一棵树或一张可编辑表格：菜单页换掉手写递归树与 9 个原生控件，角色页把列表换成 `DataTable` 并把三份数据拆开取数，多语言页把手写 table + pager 换成 `DataTable`、两张内联表单换成弹窗。**IAM 合计 55 个探针场景**（11+13+7+8+8+8），0 未捕获异常。
- **台组件累计三处修正**（都不是页面能自己解决的）：`CimInput.autoComplete`（P15）、`.cim-field > .ant-switch` 的宽度（P16b）、`DataTable` 的 `flat`/`onRowClick`/`pagination` 在 P16c–d 首次被跨页复用（能力本身 P8 已有）。
- **approval 9/9 + 3 弹窗迁移完毕（P17–P20）**：`Audit` / `Done` / `Initiated` / `Dashboard` / `Callbacks` / `Todo` / `Definitions` / `Designer`（骨架）/ `WeComCallback` + `DetailModal` / `ResubmitModal` / `CompleteModal`。**approval 合计 47 个探针场景**（13+16+10+8），0 未捕获异常。三个应用至此全部收敛到 `@cim/*`，且 approval 是唯一「旧消息层整体删除」的应用（`Modal` / `ToastHost` / `toastStore` 三件退场）。
- **approval 这一轮修掉的缺陷比前两批都多，且多与「取数姿势」有关**：已办的关键字只过滤当前页、工作台吞掉全部错误导致 KPI 全 0、发起弹窗的自激请求循环、草稿按「第一个槽」加载导致串台、待办刷新后旧勾选残留、复制提示先于实际复制、回调事件类型只登记 1/5（其余 humanize 成半截英文）。共性：**页面自己管 `loading`/`error`/分页/勾选时，错都错在「状态与数据不同步」**——这也是把这三件事交给 `useResource` / `DataTable` 的直接理由。
- **铁律不变**：**新页面一律用 `@cim/*`**。

---

## 11.5 数据层主从动线与域自注册（2026-11-30 平台化下沉）

### @cim/data：useMasterDetail（主从动线状态机）

「左列表 + 右详情」高频动线（搜索→点选→就地编辑→保存，全程零弹窗）的统一状态机，
从 MDS useMasterDetail 泛化下沉（四踩坑结晶一并沉淀）：

- **锁端口注入** `lock?: { claim(id); release(id) }`——各 ap 接自己的锁 API（包不统一业务端点）；
- **文案端口注入** `texts`（纯字符串，页面用 t() 生成）——文案归属各 ap 的 i18n，包不内置；
- 脏检查口径固化在引擎里：切行确认只在 mode ≠ view 时询问，且页面必须以「进入模式时的
  种子快照」为 isDirty 基准（initial*Ref），否则刚进模式就误弹「放弃修改」。

宿主可写薄适配保留旧签名（MDS `lib/useMasterDetail.ts` 即此形态：lockType→lock 端口 + mds.common.* 文案），页面零改动。

配套：@cim/ui 的 `CimConfirmOptions` 补 `ok?: ReactNode` 纯文本入口（title/content 同款 key 双轨）。

### @cim/shell：mergeDomainMessages（域文案自注册约定）

与后端 DomainModule SPI 同哲学的**前端域自注册**：宿主 ap 建 `src/domains/<域>/`
三件套（perms.ts / types.ts / messages.ts），中央 messages 用 `import.meta.glob`
构建期收集后经 `mergeDomainMessages(frags, 'zh'|'en')` 并入——**加域中央文件零改动**。

⚠️ `import.meta.glob` 是 Vite 构建期静态替换，必须以字面量出现在宿主源码
（不能封装进本包）——本包只提供合并与类型；glob 相对路径以宿主 messages.ts 所在目录为准。

## 11. 非目标

- 不做微前端（qiankun / Module Federation）——五个应用独立部署，无运行时集成需求
- 不做 SSR
- **不把 antd 暴露给业务代码**：antd 只在 `@cim/ui` 内部使用（页面只 import `@cim/ui`）。
  这不是"不封装第三方库"，而是"只在一处封装"——换实现只改一个包，页面零改动。
- 不接管业务状态管理：各 ap 的 zustand store 各自持有，`@cim/*` 只提供会话（token/权限/语言/密度）
- 不统一业务 API 层：`rmsApi.ts`、`approvalApi.ts` 这类域 API 留在各 ap

## 12. 待定项

| # | 事项 | 现状 | 定稿时点 |
| --- | --- | --- | --- |
| 1 | 外壳模型（配置驱动 vs 组合件） | **已定稿（§8.1）**：配置驱动（`ShellNavGroup[]`）+ 两个插槽（`roleBadge` / `topbarExtra`）；`@cim/shell` 已落地，§10.5 | 已定稿 |
| 2 | HTTP 传输层是否合并到 `@cim/data`（双实例 + 拦截器 + `Result` 解包） | **暂不合并**。事实：RMS 与 IAM 的 `lib/api.ts` 除 `downloadBlob` 外逐行相同；但 approval 的契约不同（成功返回**裸数据**而非 `Result`，操作人放 body 不走 Bearer）。合并要么逼 approval 改契约，要么让公共层长出开关，两头都不划算。附带代价：`useResource` 的 abort 只能丢弃回包、不能断连接 | API 层收敛时重估 |
| 3 | 字典条目 i18n 化：`itemValue` 单列多语言，还是复用 `sys_i18n` 键 | `sys_dict_item` 当前只有 `itemValue` 一列；`useDict` 已按「`itemValue` 就是当前语言的展示值」落地在 `@cim/ui`，P5 **未**并入 `@cim/i18n`（§6.1 的区分） | 字典接入 CMS 时 |
| 4 | 是否需要「高对比」第三套主题（车间大屏） | 已列需求，未定是否独立档 | P1 后按现场反馈 |
| 5 | 列定义是否由后端下发（参考实现的 `viewId` → 视图模型） | 现为前端声明 + 本地偏好；后端无视图模型表 | 视"不同角色看不同列"是否为真需求 |
| 6 | 路由级拆包以抵消 antd 体积 | **已完成（§10.4）**：三应用均按路由 `lazy()` + `manualChunks` 分组；RMS 首屏 index 95 KB | 已定稿 |
| 7 | `DataTable` 虚拟滚动的行高策略（固定行高 vs 动态测量） | **已定稿**：沿用 antd 默认行高（按 `size` 档），不自己测量 | 已定稿 |
| 8 | `--bg/--panel/--primary` 等基础变量无 `--cim-` 前缀 | 改名要动约 4000 处引用（各 ap styles.css 全在引用） | 暂缓，等外壳层统一时一并改 |
| 9 | 把 RMS（1698 行）/ approval（876 行）的译文灌进 `sys_i18n`，以切到后端驱动 | RMS 库**有表无行**（starter 的 V2000 随库建好，端点可用）；approval 服务端未引 starter。两者适配层已预留 `remote`，种子上库后各加三行即可切；在此之前内置包是唯一来源 | 出现「运营要改文案但不发版」的需求时 |
