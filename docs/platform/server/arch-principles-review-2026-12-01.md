# 架构原则符合性评审（2026-12-01）

> 评审方法：对照腾讯云《万字详解架构设计》（架构=要素+结构+连接；TOGAF 四架构分层；15 条普适原则；6 个误区）逐条核实本仓库代码，**每条结论都有代码级证据**，不做泛泛而谈。
>
> 范围：platform/server（12 模块）、platform/web（@cim 五包）、business 五 AP。

---

## 1. 结论速览

| 原则（文章 §5） | 现状 | 评级 |
|---|---|---|
| 5.1 N+1 冗余 | **AP 内部分机制是单实例陷阱**（§3-G2） | ⚠️ 有缺口 |
| 5.2 回滚设计 | Flyway 迁移不可变 + API `/api/v1` 版本化 | ✅ |
| 5.3 禁用/降级开关 | 开关走 properties（cim.mq.enabled 等），无集中配置中心 | ✅（够用，见 §4 防过度设计） |
| 5.4 监控设计 | **obs 装备齐全但业务 0 接线**（§3-G1） | ⚠️ 最大缺口 |
| 5.6 成熟技术 | Spring Boot 3 / Flyway / JWT，无炫技项 | ✅ |
| 5.7 故障隔离 | 按 AP 分应用（iam/mds/rms/approval/mes），mes-ap 空壳预留 | ✅ |
| 5.8 水平扩展 | 无状态 JWT + DB 编辑锁；种子编排缺多实例守卫 | ⚠️ 见 G2 |
| 5.12 异步设计 | mq-starter（outbox/幂等/熔断）齐备，**业务 0 使用**（§3-G3） | ⚠️ 休眠（有意预留，需定边界） |
| 5.13 无状态设计 | 会话无状态；幂等/锁/SSE 有 InMemory 默认实现 | ⚠️ 见 G2 |
| 5.14 前瞻性 Now+1/N+2 | mes-ap 空壳、四 MQ provider SPI、多级缓存、SSE fanout 均已预留 | ✅ |
| 5.15 自动化 | 全量测试 + 棘轮 + 种子编排可重复启动 | ✅ |

**总体判断**：技术架构层的「组件复用」（文章 §1.2：组件=物理单元，目的是单元复用）已是强项——五个技术 starter 全部真实实现且带 SPI（kafka/pulsar/rabbit 三 provider、InMemory/Redis 双实现自动择优）。**本轮真正要补的不是「再造组件」，而是把已建成的装备接入业务（G1）和消除多实例陷阱（G2）。**

---

## 2. 已达标项的证据（不重复展开）

- **API 契约规范**（文章「规范」要素）：`/api/v1` 路径版本化 + Result/BizCode 统一契约 + `ApiContractVerifier` 强校验 + `@RawResponse` 下载显式化。
- **域扩展性**：R1–R4 收官后，加业务域 = 后端 1 个 Module + 前端 1 组域文件；种子编排拓扑化、域自注册（后端 SPI + 前端 glob 合并）。
- **边界治理**：跨域直引 45→0（XxAccess 门面）+ `PackageBoundaryRatchet`（已泛化至 spring-support test-jar，全平台可用）。
- **数据架构**（文章 §03 数据架构）：双方言 Flyway（宿主 V1–999/system V1000–/i18n V2000– 编号域隔离）+ 审计/历史/租户列在 cim-jpa-starter 统一处理。

---

## 3. 缺口清单（按优先级）

### G1 监控设计缺「设计期接线」（原则 5.4）— 优先级 P1

**证据**：`cim-obs-starter` 有 `MetricsRegistry`/`OtelTracingConfig`/敏感日志脱敏，但 MDS 业务代码 `MetricsRegistry|@Timed|MeterRegistry` 命中 **0 处**；`application.yml` 无任何 `management:` 配置段。装备在库、无人使用——正是文章说的「研发人员基本没有服务监控意识，都是出现问题后再想办法」。

**改法**（最小接入集，不追求覆盖）：
1. `GlobalExceptionHandler` 统一打点（按 BizCode 维度计数）——异常指标一处接线全域生效；
2. `SeedOrchestrator` 已自带耗时日志 → 升级为 Timer 指标；
3. `application.yml.example` 补 `management.endpoints.web.exposure` 与 OTel 导出样例（health/probe 交给 k8s 或 systemd 就绪判断）；
4. nonfunctional-design.md 补「监控指标清单」一节（哪些 BizCode 告警、哪些 Timer 必须存在）。

### G2 多实例水平扩展的三处单实例陷阱（原则 5.1/5.8/5.13）— 优先级 P1

**证据**：
1. `SeedOrchestrator` 无任何分布式守卫——两个实例同时启动时 check-then-insert 型种子存在并发竞争；CatalogSeed 失败即中止启动，竞争落败方可能直接启动失败；
2. `MqAutoConfiguration` 幂等 store 默认 `InMemoryIdempotencyStore`（Redis 缺席时静默降级）——多实例下消费重复；
3. `cache-starter` 的 `LocalLockProvider`/`LocalCaffeineCache`、`notify-starter` 的 `LocalSseFanout` 同理：**默认实现单实例正确、多实例静默错误**。

**改法**：
1. SeedOrchestrator 加启动互斥：优先用 DB 行级租约（一张 seed_lock 表，拿不到锁等待重试；种子本就幂等，锁只为防并发撞 UK）。放 spring-support，跟随 auto-config；
2. 平台规范一条：**凡 InMemory/Local 前缀的默认实现，javadoc 必须写明「仅单实例正确；多实例部署必须启用对应 Redis 实现」**，并在 deploy/runbook 里固化「多实例 = Redis 必选」的检查项；
3. cache/notify 的 Redis 实现已有，只需文档与启动期探测：检测到 `cim.ap.instances>1` 而 Redis 未配时启动告警。

### G3 集成事件机制休眠——定边界而非全量接入（原则 5.12）— 优先级 P2（Now+1 预留，非缺陷）

**证据**：`DomainEvent|EventPublisher|IntegrationEvent|@MqListener` 在 MDS 业务代码命中 **0 处**。跨域协作目前全部同步直调（XxAccess 门面）。

**判断**：MDS 是管理面主数据系统，写路径同步返回是正确选择——**现在全量事件化反而违反文章误区 4「为虚无的未来埋单」**。但 Auto3 升级的 MES 集成（设备事件流、E84、EDC 采集、审批回调）是天然异步场景，outbox 已备好。要做的是**防劣化的边界规范**，写进 api-convention.md：
- AP 内跨域协作 → `XxAccess` 门面（现状延续）；
- 跨 AP 集成 → 一律走集成事件（outbox + MQ），**禁止 HTTP 直调对方 AP 内部接口**（现无违规，规范先于第一个违规出现）；
- 何时事件化触发条件：出现「A 域写后必须通知 B 域但 B 失败不应回滚 A」的需求时。

### G4 数据架构：tenant 与 multi-site 语义边界未定 — 优先级 P2

**证据**：platform 有 `tenant` 机制（TenantPort），MDS 实际用 `Site` 五层做多厂区（multi-site-design，V35 尺寸贯穿全域），业务代码 tenantId 仅 MeController 一处出现。两套「隔离维度」并存而边界未文档化——未来接第二座厂时会出现「该建 Tenant 还是建 Site」的分歧。

**改法**：在 multi-site-design.md 补一节裁决：**Site 是业务主数据维度（车间内物理分区），tenant 是部署/数据隔离维度（独立数据库或独立 schema）**；单库多厂 = 多 Site，独立库 = 多 Tenant。一行规范，避免将来数据架构返工。

### G5 业务架构四视图总图缺失 — 优先级 P3

**证据**：文章 §03 按 TOGAF 分业务/应用/数据/技术四架构；docs 里有 blueprint、layer-design、nonfunctional 等单篇，但缺一张「四视图一页纸」总图说明 AP 划分依据（业务架构→应用架构的映射：为什么 iam/mds/rms/approval 是四个 AP 而不是一个）。

**改法**：docs/platform/server/design.md 开头补四视图小节（或独立一页），重点是**应用架构的拆分依据与未来 mes-ap 的接入方式**（mes-ap 空壳已预留，需写明它将以什么契约接入：独立 AP + 集成事件，见 G3）。

---

## 4. 明确不建议做的（对照文章六大误区，防过度设计）

| 不做 | 理由 |
|---|---|
| 不上 Apollo/Nacos 配置中心 | 文章误区 4：为虚无的未来埋单。内网单厂规模，properties + 启动期校验够用；等开关数量 >30 或需要运行时热推再评估 |
| 不拆微服务 | AP 粒度已是正确的故障隔离单元；文章「为微服务化而拆分」反面案例即 8 服务拆分后无人敢动 |
| 不做多活数据中心 | 单厂内网系统，5.5 原则不适用；做数据库主备 + 每日备份即可 |
| 不做泛型 CRUD 基类 | 已在上轮评审裁决：抽象泄漏成本 > 收益（文章误区：抽象不服务业务就是负债） |
| 不把 DomainEvent 强推给存量业务 | G3 已裁决：边界规范先行，接入等真实异步需求 |

---

## 5. 行动路线

| # | 事项 | 量级 | 状态 |
|---|---|---|---|
| P1-1 | SeedOrchestrator 启动互斥（DB 租约，放 spring-support） | 小 | 待排期 |
| P1-2 | 可观测最小接线：异常打点 + yml 样例 + nonfunctional 指标清单 | 小 | 待排期 |
| P1-3 | 多实例默认实现 javadoc 规范化 + runbook「多实例=Redis 必选」检查项 | 小 | 待排期 |
| P2-1 | api-convention.md 补「跨 AP 一律集成事件」边界规范 | 文档 | 待排期 |
| P2-2 | multi-site-design.md 补 tenant/site 语义裁决 | 文档 | 待排期 |
| P3-1 | 平台四视图总图 + mes-ap 接入契约 | 文档 | 待排期 |

> P1 三项是代码级改动且量级小；P2/P3 纯文档。全部完成后，本仓库对文章 15 条原则的符合度从「装备齐全、业务欠接」升级为「设计期即考虑监控/扩展/回滚」的完整闭环。
