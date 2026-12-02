# MDS ↔ MES 集成设计裁决（分库 + 发布订阅 + 执行态投影）

> 状态：**已裁决（2026-12-02）**。本文回答「MDS 建模、MES 执行，不同库会不会表重复」，
> 并把五项开放问题一次性拍板；落地设计以 [md-distribution-design](../../mds-ap/server/md-distribution-design.md)
> 的发布—订阅模型为骨架，修正其中与代码现状不符的 Delta 源假设。
>
> 铁律：跨 AP 集成一律集成事件（outbox + MQ），禁 HTTP 直调对方 AP 内部接口（api-convention §8）。

---

## 0. 一句话结论

**同库排除；采用 MDS 单一事实源 + 发布订阅分发；MES 只建「执行态投影表」，不复制 MDS 建模表。**

「MES 里表重复」不是一个对错问题，而是**建表形态**问题：

| 层次 | 表现 | 裁决 |
| --- | --- | --- |
| 物理表复制 | MES 原样建 `cim_flow` / `cim_step`，字段、版本、ECN 历史全搬 | ❌ 禁止：双写边界不清，改一边忘一边 |
| 数据副本 | MES 存 `flow_code + 版本 + 生效状态`，结构与 MDS 不同 | ✅ 允许：派工热路径不能跨库查 |
| 执行态投影 | 投影表只有 `mds_id + mds_version + 派工必需字段 + MES 本地 WIP 关联`，其余运行时 resolve | ✅ **目标形态**：DDD 视角不是重复，是 MES 有界上下文自己的模型 |

---

## 1. 五项裁决（用户授权按最优方案拍板）

| # | 问题 | 裁决 | 理由 |
| --- | --- | --- | --- |
| D1 | MES 定位 | **只做 WIP 执行 + 执行态投影展示**；不在 MES 查询 MDS 完整主数据（配方全文、ECN 全文、历史版本库） | 热路径自治、冷路径回 MDS；避免「复制一套 MDS」 |
| D2 | 发布延迟 | **秒级事件推送（outbox + MQ）**；不做强一致「改完立即生效」 | 半导体 MES 工艺变更走 ECN 受控生效，秒级足够；强一致会把两个 AP 耦合成分布式事务 |
| D3 | 客户强制同库 | **视为另一种部署形态，不写兼容层**；产品默认分库 + 事件分发 | 同库只是把两个 AP 的数据源指向同一 schema（表前缀已隔离），代码零分支；不做「有时候 HTTP、有时候事件」双轨 |
| D4 | 多厂模型 | **一厂一套库（tenant = 部署隔离），Site = 业务主数据**；订阅按 `siteCode` 范围 | 沿用 multi-site §0.3 裁决，不引入第二套隔离维度 |
| D5 | 触发方式 | **MDS 写入/ECN 生效自动发布 DELTA**；人工只做「重发」，不做发布审批卡点 | 审批已在 ECN 环节（change-mgmt §4.5），再审批一次等于双闸门，只会漏发 |

---

## 2. 目标架构

```
┌──────────────────────── MDS（建模态 · hub）────────────────────────┐
│  cim_flow / cim_flow_step / cim_recipe / cim_equipment ...          │
│  版本化 + ECN + 历史 + 冻结/激活状态机                              │
│                                                                     │
│  写入 → ReleaseService 生成批次 → mds_md_release(_item)             │
│                              → outbox → IntegrationEvent            │
└──────────────────────────────────┬──────────────────────────────────┘
                                   │ cim.mq（at-least-once）
                                   ▼
┌──────────────────────── MES（执行态 · spoke）───────────────────────┐
│  @MqListener → 幂等过滤 → mes_md_projection（投影表）                │
│                                                                     │
│  WIP 派工/追踪读投影表（本库、秒级）                                 │
│  需要配方全文/历史 → 引导到 MDS，不在 MES 复制                       │
│  消费回执 ACK → MDS mds_md_delivery → 对账                          │
└─────────────────────────────────────────────────────────────────────┘
```

### 2.1 为什么不是「同库」

- 同库把两个有界上下文的 schema 放进一个物理库，短期省了分发代码，长期得到：**双写边界不清、模型互相污染、发布节奏耦合、一个 AP 的迁移挡住另一个 AP 的部署**。
- 上扬的「发布」策略与我们的选择一致（方案②）；差异只在 MES 侧表建多厚——本项目选最薄的执行态投影。
- 若客户合同硬约束同库：两 AP 数据源指向同一 schema，表前缀 `mds_` / `mes_` 已隔离；**代码无分支、无兼容层**，只是部署形态变化。

### 2.2 为什么不是「MES 全量复制」

- 复制 = 每加一个 MDS 字段就要同步改 MES 表 + 分发载荷 + 消费代码，三处改动。
- 投影 = MDS 加字段不影响 MES，除非派工真的需要——那时才扩投影表。这是扩展性差异的关键。

---

## 3. 事件契约（第一阶段：FLOW 域）

### 3.1 主题与事件类型

| 项 | 值 |
| --- | --- |
| topic | `mds.md.released` |
| type | `MD_RELEASED` |
| aggregateType | `MD_RELEASE` |
| aggregateId | releaseId |
| version | release 序号（单调递增） |
| payloadType | `MdReleasedPayload` |
| headers | `tenantId` / `siteCode` / `traceId` / `triggerRef`（ECN 号，可空） |

### 3.2 载荷（薄投影，不含建模全文）

```java
/** 发布载荷：只含派工必需字段 + 版本锚点。完整建模数据在 MDS，按 mdsId+version resolve。 */
public record MdReleasedPayload(
        String releaseId,       // 批次锚点，幂等键
        String domain,          // FLOW / RECIPE / EQUIPMENT ...
        String siteCode,        // 订阅范围
        String entityId,        // MDS 侧主键
        String entityCode,      // flow_code 等业务编码
        long   mdsVersion,      // MDS 实体 @Version
        String state,           // ACTIVE / FROZEN / DISABLED（域状态）
        String name,            // 展示名
        String payloadRef,      // 大载荷外置引用（配方 body / 点表），可空
        String occurredAt       // ISO-8601
) {}
```

### 3.3 不变量

1. **幂等键 = `domain + entityId`**（2026-12-02 修正：原写 `releaseId+entityId` 会让同一实体
   每次发布落成新行，那是事件日志不是投影）；MES 侧唯一索引
   `uk_mes_md_projection(domain, entity_id, deleted)`，`releaseId` 只记最新批次锚点。
2. **版本单调**：MES 只接受 `mdsVersion >= 本地 version`，旧版本事件直接丢弃（防乱序回退）。
3. **载荷里不放完整建模对象**：`payloadRef` 只是引用；MES 不解析 MDS 内部 XML/配方正文。
4. **一次发布一个批次号**：同批次多实体共享 `releaseId`，消费侧逐实体幂等。

---

## 4. MES 侧投影表（第一阶段）

`mes_md_projection`（H2/MySQL 双迁移，V1）：

| 列 | 说明 |
| --- | --- |
| `id` / `tenant_id` / `version` / `deleted` / 审计列 | 平台 `BaseDefData` 约定 |
| `release_id` / `entity_id` / `entity_code` | 溯源锚点；`(domain, entity_id)` 唯一 |
| `domain` / `site_code` / `state` / `name` | 投影字段 |
| `mds_version` | MDS 版本锚点（单调校验） |
| `payload_ref` | 大载荷外置引用（可空） |
| `synced_at` | 消费落表时间 |

**刻意不做**：`flow_xml`（画布 XML）、`recipe body`、`ECN 全文`、`历史版本表` —— 这些是建模态，留在 MDS。

---

## 5. 一致性与运维

| 场景 | 机制 |
| --- | --- |
| 消息重复 | 消费幂等过滤（平台 `IdempotencyStore`）+ 投影表唯一键双保险 |
| 消息乱序 | `mdsVersion` 单调门，旧版本丢弃 |
| 消息丢失 | outbox 不丢 + `MdDelivery` ACK 回执 + 未 ACK 告警 |
| 首次接入 / 基线重建 | MDS 生成 SNAPSHOT 批次，MES 全量加载投影表 |
| 断点续传 | `mds_md_subscription.last_ack_release` 记锚点，重连从锚点+1 |
| 对账 | 定期比对 MDS 当前版本 vs MES `mds_version`，差异告警 |
| 回滚 | MDS 发布新版本（禁用旧版），MES 消费后 state=DISABLED；不做「反向删除」 |

---

## 6. 实施路线（分阶段，不做兼容层）

| 阶段 | 内容 | 验收 |
| --- | --- | --- |
| **P1（本次落地）** | mes-ap 可运行骨架 + 投影表 + FLOW 域发布/消费闭环 + 幂等/版本单调单测 | mes-ap 启动、H2 迁移、发布 3/3 + 消费 4/4 绿 |

### 6.1 P1 落地要点

- **发布端**（MDS）：`MdReleasePublisher` 在 Flow `activate`/`disable` 的同一事务内经
  `OutboxIntegrationEventPublisher.publish()` 入队；**MQ 未装配时 no-op**（本地起步/单测无 broker
  不阻断业务）。刻意**不注册 NoOp bean**，用 `ObjectProvider.getIfAvailable()`——指标端口的已踩坑：
  NoOp 占 bean 名会让下游 `@ConditionalOnMissingBean` 永不生效。
- **消费端**（MES）：`@MqListener(topic="mds.md.released", group="mes-projection")` → 幂等落表；
  版本单调门丢弃旧版本；载荷不含 flow_xml（只带 `payloadRef`）。
- **无 ACK**：回执/对账属 P2（五表管理面），P1 不做半个。
| P2 | md-distribution 的 `consumer/subscription/release/item/delivery` 五表 + SNAPSHOT/DELTA 批次服务 + ACK/重投/断点续传 | 多消费者、多域、对账 |
| P3 | 扩 RECIPE / EQUIPMENT / REF_DATA 域投影；ECN 生效自动触发；生产配置（Kafka/Pulsar + Redis 幂等） | 全主数据域覆盖、生产灰度 |

**P1 边界**：不实现五表管理面（消费侧只做幂等投影），不实现 PULL（跨 AP 禁 HTTP 直调），不实现 SNAPSHOT（H2 空库首次无需基线）。这些属于 P2，不是「先做个简版」，而是明确的阶段边界。

---

## 7. 明确不做（架构误区反推）

- ❌ 同库双写 / 视图直查对方库
- ❌ 跨 AP HTTP 直调（api-convention §8）
- ❌ MES 复制 MDS 建模表、历史表、XML
- ❌ 为「客户可能同库」写分支兼容层（部署形态 ≠ 代码分支）
- ❌ 用 `DomainEvent`（进程内）代替 `IntegrationEvent`（跨 AP 线缆格式）
- ❌ 强一致分布式事务（ECN 受控生效 + 秒级事件足够）

---

## 8. 与既有文档的关系

- [md-distribution-design](../../mds-ap/server/md-distribution-design.md)：发布—订阅机制主文档（P2 落地依据）；本文修正其 Delta 源假设（见该文 §9）。
- [multi-site-design](../../mds-ap/server/multi-site-design.md) §0.3：tenant/Site 语义裁决来源。
- [api-convention](../../../platform/server/api-convention.md) §8：跨 AP 集成事件边界。
- [design.md](../../../platform/server/design.md) §1.1.1：一 AP 一库 + mes-ap 接入契约。
