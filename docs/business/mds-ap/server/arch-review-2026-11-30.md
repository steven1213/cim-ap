# MDS 后端架构评审（2026-11-30）

> 评审范围：`business/mds-ap/server`（269 个 Java 文件 / 32,243 行 / 19 业务包 + 装配层）。
> 维度：抽象、设计模式、高扩展、低耦合。证据全部来自当日代码扫描（见 §1–§3），
> 整改动作见 §4（已完成），路线图见 §5（待排期）。

## 0. 总评

**平台底座抽象 A，域内设计 B+，扩展性 B-，域间耦合 B。**

底座（`cim-core` / `cim-spring-support`）质量高于业务接线质量：审计/主键/软删/乐观锁
统一在 `BaseDefData`，基础设施依赖全部 Port 反转；但「加一个业务域」的接线成本和
域间依赖方式是两笔明确的架构债。本轮已完成两笔低成本整改（§4），结构性改造留 §5。

## 1. 做到位的（保持）

| 维度 | 事实 |
|---|---|
| 依赖倒置（底座） | `Auditable`/`BaseDefData`（审计 8 列 + `@Version` 乐观锁 + `deleted` 软删 + 应用层时间有序 ID）；填充经 `EntityLifecycleCallbacks` + `CurrentUserPort`/`TenantPort` 端口反转 |
| 单一事实源 | `flow/ContextResolver`：无 IO 纯函数解析 ContextChain（L0 工序→L1 流程→L2 节点覆盖），每字段带来源标注；校验/对比/导出/画布四链路强制共用；`ResolveCtx` 不可变 record 数据袋 |
| 分层纪律 | 44 个 Controller 全部薄壳（典型 60 行=路由+`@PreAuthorize`+`Result.ok`）；业务在 37 个 AdminService（10,924 行）；统一 `/api/v1/mds` + Result 包装 + `ApiContractVerifier` 启动期契约强校验 |
| 不变量集中 | 状态机 allowlist 守门（`StateModelAdminService.validateTransition`）、建后不可改字段、被引用反向拒删、唯一键 409 语义化 |
| 安全设计 | DynamicQuery SQL 三层验证（解析→白名单→超时/封顶）、运行时只读 |
| 数据访问 | 69 Repository 全 JPQL（0 nativeQuery）；`search(...)` 文本块 JPQL 模式 28 处统一 |
| 测试镜像 | 15 个测试包与主包一一对应（31 类 146 用例），每域独立 H2 |

## 2. 三个差距（评审时状态）

### 2.1 加域成本 O(7)——最大硬伤

加一个业务域需要改动：Flyway（双方言）、`MdsPermissions`（498 行手维护常量 + `all()` 列表）、
`MdsConsoleCatalog`（1051 行：菜单+权限+角色+译文）、`MdsBizMessages`（602 行）、
`MdsDictSeedService`（378 行）、`EditLockSupport.TABLES`、`LocationLockController.EDIT_PERM`
（前端另有 permCodes/messages/types）。每个中央文件都是修改热点与合并冲突源，漏一处即运行期
缺陷——历史案例：`EDIT_PERM` 漏 7 域导致「无操作权限: null」。

**改法**：`MdsDomainModule` SPI——各域包自注册一个 Module（`permissions()/menus()/
messages()/dicts()/lockTables()`），Spring 收集 `List<MdsDomainModule>` 遍历装配，中央文件
变装配器。与前端 `import.meta.glob` 页面自注册同哲学。（§5-R1）

### 2.2 域间依赖是实体/仓储直引，不是契约

评审扫描到的跨域 `Cim*` 直引共 **80 处 / 45 条边**（明细见
`MdsPackageBoundaryTest.ALLOWED_EDGES`）：`flow→equipment` 22 处、`wiprule→site` 19 处、
`edc→flow` 10 处、`reticle↔flow` 双向。任一域改实体签名即跨域编译雪崩。

**改法**：棘轮钉死 + 存量逐步收敛——`MdsPackageBoundaryTest`（§4.3）把存量边快照成
`ALLOWED_EDGES`，**只减不增**；新增引用必须走对方 AdminService 门面或防腐接口
（范例：§4.2 reticle 反转）。

### 2.3 启动期种子依赖靠 @Order 运气

全部 Runner 同为 `@Order(LOWEST_PRECEDENCE)`；`DynamicQueryDemoSeed` 注释自认
「Runner 时序：字典种子同为 ApplicationRunner，先后不定」；`ProcessDemoSeed` 用
「显式先跑前置种子」（`dictSeedService.seed()`）补，`WipRuleDemoSeed` 又是另一种写法。
**改法**：SeedOrchestrator 显式 `dependsOn` 拓扑排序；目录种子（系统正确性）与
DemoSeed（演示数据）失败语义分离。（§5-R3）

## 3. 其它观察

- Service 无接口、CRUD 骨架 30+ 份重复：务实取舍可接受；泛型 CRUD 基类**不建议**
  （抽象泄漏成本 > 收益）。
- `requireText/trimToNull/blankToNull` 私有副本 30 份、两种语义口径（i18n 消息键版 vs
  硬编码中文版）——属真横切，已收敛（§4.4）。
- `reticle` 直接 import flow 仓储做删除守门——已反转（§4.2）。

## 4. 本轮整改（2026-11-30，已完成）

### 4.1 editlock 基础设施搬出 site（消灭最大耦合源）

`EditLockDefData` / `EditLockSupport` / `EditLockProperties` / `LocationLockController`
从 `site` 包迁至新包 **`com.cim.mds.server.editlock`**（70 个文件 import/包声明重写）。
此前 site 包被 10 个包依赖（EditLockDefData ×42 + EditLockSupport ×24 处 import），
均为编辑锁机制宿主错位所致——`editlock` 成为对全域开放的横切基础设施包后，
site 回归「五层结构域」本位。

### 4.2 reticle↔flow 双向依赖反转

新增 `reticle/ReticleReferenceChecker`（防腐接口）+ `flow/FlowReticleReferenceChecker`
（实现，持有 `CimOperationRepository`/`CimFlowStepRepository`）。`ReticleAdminService`
删除守门改经接口询问，reticle 不再 import flow——依赖转为单向 flow→reticle。

### 4.3 包边界棘轮测试

新增 `arch/MdsPackageBoundaryTest`（纯 JUnit 源码扫描，零新依赖）：
- R1：跨域 `Cim*` 实体/仓储直引对照 `ALLOWED_EDGES`（45 条存量边快照），**新增即红**；
- R2：`console` 只允许被 `*Seed` 类引用。

### 4.4 文本守门收敛 `support/Guards`

30 份私有副本收敛为 `Guards.requireText / requireTrimmed / blankToNull / trimToNull`：
- 口径统一到 i18n 消息键 `mds.common.fieldRequired`（原 14 处硬编码中文
  `field + " 不能为空"` 的副本属口径分裂，一并修正）；
- `requireTrimmed`（校验+trim 返回值）收编 EdcAdminService/FlowRuleService/ReasonCodeAdminService
  的同语义副本；EdcPlanService 的跨类限定调用（`EdcAdminService.requireText`）一并转正；
- 保留两处**域内专用变体**：dq 两文件的 `requireText`（专用消息键 `mds.biz.dq.fieldRequired`）。

### 4.5 验证

- `mvn compile` / `test-compile` 绿；全量测试（146+1 用例）通过；
- 服务端四 web tsc 无涉（本轮纯后端）。

## 5. 路线图（待排期）

| # | 事项 | 动作 | 回报 | 状态 |
|---|---|---|---|---|
| R1 | **域模块 SPI 自注册** | `MdsDomainModule` 接口 + 装配器改造 5 个中央文件 | 加域从改 7 个中央文件 → 新包 + 1 个 Module 类；消灭合并冲突源与「漏接线」类缺陷 | **✅ 完成**（2026-11-30）：`meta` 包契约（`MdsDomainModule` + MenuDef/PermDef/RoleDef/TextDef/DictDef + `MdsRoles`）；种子服务合并模块贡献并 fail-fast 撞键校验；editlock 表白名单/准入映射接模块。**19 个业务域全部迁移为 XxModule**：批次一 wafemap/reticle/carrier/inspection/namingrule/reason/statemodel（fd8a63a）→ 批次二 site/equipment/wiprule/edc/consumable/dynamicquery/shift（b78866e）→ 批次三 flow（b6f4879，最大包）。control 域无自有资产豁免；Shift/EDC admin-only 无 roleGrants。种子计数守恒（权限+183·菜单+191·授权+640·译文 zh+457/en+455 与迁移前基线精确一致）；超管显式清单并入模块权限码（补 -28 缺口）。中央文件只剩平台级静态部分（overview/grp.product·equipment·system/平台管理页/SYS·ORG·USER 码/common+editlock 文案） |
| R2 | **存量 45 条边收敛** | 按边逐个改门面/防腐接口（棘轮只减不增）；优先 `flow→equipment`（22 处）与 `edc→flow`（10 处） | 域可独立演替，实体签名变更不再跨域雪崩 | **✅ 完成**（2026-11-30）：跨域 `Cim*` 直引清零，`ALLOWED_EDGES` 45→0。收敛范式 = 每个被依赖域一个 `XxAccess` 跨域门面（EquipmentAccess/SiteAccess/FlowAccess/ReticleAccess，返回 Brief 摘要 record 或标量）+ 既有 AdminService 补跨域守门方法（edc/inspection）+ 既有防腐接口（ReticleReferenceChecker）。种子（*Seed）明确豁免（跨域 demo 装配器，同 console 哲学）；棘轮扫描加固至全限定名任意出现（import 之外的内联引用同捕，堵 6 条盲区边）；VT_* 值类型契约常量宿主唯一化至 ParamDefAdminService。全量 147 测试绿（58f1081/f60ad13） |
| R3 | **SeedOrchestrator** | 种子显式 `dependsOn` 拓扑排序；目录种子与 DemoSeed 失败语义分离 | 根治「@Order 同级时序不定」与三种 workaround 并存 | **✅ 完成**（2026-11-30，b9b26e7）：新包 `seed`——`SeedUnit`（id/dependsOn/seed）+ `CatalogSeed`（目录种子，失败即启动失败）/`DemoSeed`（演示种子，失败仅告警）语义分离 + `SeedOrchestrator`（MDS 唯一 ApplicationRunner，Kahn 拓扑排序；撞 id/未知依赖/依赖环 fail-fast，就绪队列按 id 字典序输出确定）。9 个 ApplicationRunner 全部退役（console/dict/reason-type/shift → CatalogSeed；process/edc/dq/wiprule/consbom demo → DemoSeed）；三种 workaround 根治：Runner 内显式先跑字典（process/dq）与显式先跑工艺链（consbom）改 `dependsOn` 声明，wiprule「容忍缺失跳过」改显式依赖（首启即可建出合批规则/抽检计划，不再靠重启二次补建）。`SeedOrchestratorTest` 8 用例；全量 155 测试绿；8082 真机验证 9 单元拓扑序执行、种子守恒基线精确复现（权限+183·菜单+191·授权+640·译文 zh+457/en+455） |
| R4 | 前端同步 | permCodes/types/messages 随 R1 一并事件化 | 前端接线与后端 SPI 对齐 | **✅ 完成**（2026-11-30，3cf2ec4）：新目录 `web/src/domains/<域>/`（perms/types/messages 三件套，15 个业务域与后端 Module 一一对应）。`messages.ts` 3209 行→平台键 + `import.meta.glob` 构建期合并域片段（加域**零改动**；对账拆分前后 zh/en 各 1535 键零丢失）；`permCodes.ts` 变类型化装配器（域 perms 显式 import + spread 保留 `as const` 字面量类型，页面补全/拼写检查不回退）；`types.ts` 只留平台类型（MeDto/LockState/Dict*），域类型 `export *` 桶导出维持 39 页面 import 不变。加域前端接线 = messages 0 行 + permCodes 2 行 + types 桶 1 行。验证：tsc 零错误（含负向冒烟）+ vite build 绿 |

> R1–R4 全部收官（19 域 XxModule 化 + 跨域直引清零 + 种子编排拓扑化 + 前端域自注册；155 测试绿 + tsc/build 绿）。加一个业务域的接线成本从「后端 7 个中央文件 + 前端 3 个中央文件」降到「1 个后端 Module + 1 组前端域文件（2 处一行/两行装配）」。
