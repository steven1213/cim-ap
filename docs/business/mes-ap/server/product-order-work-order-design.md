# MES Product Order / Work Order 与 ERP 集成防腐层方案（待确认）

> 状态：**方案评审稿**。本文只定义边界、模型、契约与落地顺序；确认后才开始写代码。
> 关联文档：`mds-mes-integration-design.md`（MDS↔MES 裁决 D1–D5）、`docs/platform/server/api-convention.md` §8（跨 AP 集成铁律）、`docs/platform/server/cim-mq-starter-usage.md`（事件装备用法）。
> 日期：2026-12-02。

---

## 0. 一句话结论

**Product Order（生产订单）是"生产什么/多少/何时交"的授权单，可由 MES 本地创建或由 ERP 事件下发；Work Order（工单）是 MES 把它拆成"在哪条 Flow、哪个 Site、哪批 Lot 上执行"的执行单元。两者统一由 MES 自有领域模型承载；ERP 的编码、枚举、状态、字段形态只允许在防腐层（ACL）里出现，翻译完即消失。ERP 与 MES 之间只走集成事件（outbox + MQ），不直连库、不直调内部接口；即使客户现场同库部署，代码也没有分支。**

---

## 1. 术语与边界（先把定义钉死）

术语错误会传导到表、接口、菜单和所有事件契约，因此先对齐口径。

| 术语 | 本文定义 | 归属 | 不做什么 |
| --- | --- | --- | --- |
| Planned Order（计划订单） | ERP 的计划意向，不绑定产线/设备 | ERP（L4） | 不进 MES、不建表 |
| **Product Order（生产订单）** | 正式生产授权：目标产品、数量、交期、来源与优先级；可拆 1..N 张工单。ERP 侧通常称 Manufacturing/Production Order | **MES 领域（L3）**，ERP 可下发 | 不携带工序明细；不是产品定义（Product Definition） |
| **Work Order（工单）** | MES 执行单元：绑定 Flow 版本、Site、计划数量、批次/Lot，承载派工、开工、报工、完工 | **MES 执行域** | 不复制 MDS 配方/ECN 全文 |
| Work Directive（工作指令，ISA-95 Part 4） | Work Master 的副本 + 特定工单信息（批量、物料批、资源、参数） | 概念上对应 Work Order 的 Flow 版本 + 参数快照 | P0 不另建实体，引用 MDS 投影锚点即可 |
| Lot / 批次 | 工单之下的 WIP 最小追溯单元；半导体以片数计，物理载体为 FOUP/Cassette | **MES WIP 执行域（已落地）** | 不是订单；P0 人工建批/作废留痕，Split/Merge 谱系与设备合批 Batch 留 P2 |
| Dispatch List（派工单） | 工单按工序/设备的时间化分配 | MES 排程（P2） | P0 不做 |

**命名决定（待确认 A）**：用户口径为 `Product Order`；行业与 ERP 通常写 `Production/Manufacturing Order`。方案保留 `ProductOrder` 作为代码与界面英文标识，中文统一"生产订单"，在文档中显式注明它等价于 ISA-95 的生产请求/生产订单语义，**不是产品主数据**。确认后全项目只用一个词，不再出现 Product/Production 混用。

**与 MDS 的边界**：MDS 管"怎么造"（产品、Flow、配方、WIP 规则字典），MES 管"正在造什么"（订单、工单、Lot、WIP 记账）。MES 只保存 MDS 的**执行态投影**（`mes_md_projection`，已有），不复制建模表；工单引用 `flowCode + flowVersion + 投影锚点`，派工时校验 Flow 为 ACTIVE（沿用既有业务坑约定）。

---

## 2. 目标架构与依赖方向

```
                         ┌──────────── ERP（L4 / 外部系统）────────────┐
                         │ 生产订单主数据 / 编码体系 / 状态口径         │
                         └──────┬──────────────────────▲───────────────┘
          erp.product.order.changed（入站事件）       │ mes.product.order.status（出站事件）
                         ▼                            │
┌────────────────────────────────────────────────────────────────────────┐
│ MES 防腐层 ACL（order/interfaces/erp）                                 │
│  ERP DTO → 翻译/校验/编码映射 → ProductOrderCommand                    │
│  翻译失败/业务冲突 → mes_order_inbox（待办箱），不进领域表              │
│  出站：领域事件 → ERP DTO（由 ERP 侧 adapter 消费）                    │
└──────────────────────────┬─────────────────────────────────────────────┘
                           │ 只依赖领域端口，领域层零 ERP 感知
┌──────────────────────────▼─────────────────────────────────────────────┐
│ MES 领域层 order/domain                                                │
│  ProductOrder（状态机 + 数量守恒）  →  WorkOrder（拆分 + 执行状态）      │
│  统一写入口 ProductOrderService.create(Command)                        │
│  source = LOCAL | ERP 只是字段，不是两套实现                            │
└──────────────────────────┬─────────────────────────────────────────────┘
                           │ 读 MDS 投影（本库），不跨库直查
┌──────────────────────────▼─────────────────────────────────────────────┐
│ MDS 投影 + WIP 规则字典（mes_md_projection，已有）                     │
│  flowCode/version/ACTIVE 状态、产品、优先级/Hold/合批/抽检规则          │
└────────────────────────────────────────────────────────────────────────┘
```

**依赖铁律**：`ACL → Domain` 单向；`Domain` 禁止 import 任何 `interfaces/erp` 或 ERP DTO；`Controller(本地 API)` 与 `ACL(ERP 事件)` 都调用同一个 `ProductOrderService.create(Command)`。这样"MES 创建"和"ERP 下发"是**同一条业务路径的两个入口**，不是双轨实现。

---

## 3. 领域模型与需要维护的数据

### 3.1 `mes_product_order`（生产订单主表，P0）

| 字段组 | 字段 | 说明 |
| --- | --- | --- |
| 平台列 | `id / tenant_id / version / deleted` + 审计列 | 对齐 `BaseDefData`，双方言迁移 |
| 业务主键 | `order_no`（唯一） | MES 自生成，本地与 ERP 来源同规则 |
| 来源溯源 | `source`（LOCAL/ERP）、`external_system`、`external_order_no`、`external_line_no`、`external_version` | 业务幂等键 `(source, external_system, external_order_no, external_line_no)` 仅对 ERP 来源生效（行号缺省 1）；`external_version` 做单调门 |
| 订单标识 | `order_no`（唯一）、`order_name` | 名称是可读标题，本地手填或 ERP 下发，非业务键 |
| 生产意图 | `product_code`、`product_version`、`product_description`、`qty_ordered`、`uom`、`priority` | 产品/Flow 版本以 MDS 投影为锚；产品描述是下单时点快照，不复制/不直引主数据 |
| 时间 | `due_at`（交期）、`planned_start_at`、`planned_end_at`、`confirmed_at`、`closed_at` | 计划开工/完工窗口可独立维护，未传时按交期兜底派生；统一 UTC 存储 |
| 执行状态 | `status`、`hold_reason`、`cancel_reason` | 原因码引用字典，禁止自由文本驱动状态 |
| 数量账 | `qty_assigned`、`qty_completed`、`qty_scrapped` | 派生汇总，由工单完工事务更新；**不手改** |
| 备注 | `remark`、`source_payload_ref` | 原始 ERP 报文只留引用/待办箱，不进领域主表 |

**Site 不在生产订单上**：Site 是执行位置，只在工单（及 MDS 投影/ACL 映射）中维护。ERP 的 plant 仅在防腐层用于选择站点级编码映射，不写入订单。

### 3.2 `mes_work_order`（工单，P0/P2）

`work_order_no`（唯一）、`product_order_id`、`flow_code`、`flow_version`、`flow_projection_id`、`site_code`、`area/bay/stage`（按 MDS 位置五层取必要层级）、`qty_planned`、`qty_released`、`qty_completed`、`qty_scrapped`、`status`、`scheduled_start/end`、`released_at`、`completed_at`、`hold_reason`、`version`。

**数量守恒（必须写成领域不变量）**：
- `Σ qty_planned(工单) + 待拆数量 = qty_ordered(订单)`；
- 单工单 `qty_released = qty_completed + qty_scrapped + 在制`；
- 完工数量只能由工单完工事务推进，订单汇总只读派生，禁止反向直接改订单数量。

### 3.3 `mes_erp_code_mapping`（编码映射，P1）

ERP 编码体系与 MDS/MES 主数据不共用，必须可维护而不是硬编码：`mapping_type`（MATERIAL / PLANT / WORK_CENTER / UOM / PRIORITY / REASON_CODE / FLOW）、`external_system`、`external_code`、`internal_code`、`site_code`、`enabled`、`valid_from/valid_to`。唯一键 `(external_system, mapping_type, external_code, site_code, deleted)`，允许通用映射与站点覆盖共存。

### 3.4 `mes_order_inbox`（翻译失败/业务冲突待办，P1）

`case_no`、`source_system`、`external_order_no`、`external_line_no`、`external_version`、`event_id`、`raw_payload`（JSON）、`error_code`、`error_message`、`status`（PENDING / RESOLVED / DISCARDED）、`retry_count`、`resolved_by/at`。唯一键 `(source_system, external_order_no, external_line_no, external_version)`。**作用**：坏消息不丢、不污染领域表、不无限重试——人工修好映射后可按 case 重放。

### 3.5 迁移与版本

宿主 ap 段 **V1–V999**：落地为 `V1__mes_projection.sql`、`V2__mes_order.sql`（订单/工单/映射/待办四表）、`V3__mes_order_fields.sql`（订单补充字段：名称/描述/计划完工时间，纯 `ADD COLUMN`）、`V4__mes_order_drop_po_site.sql`（移除 `mes_product_order.site_code`，Site 只在工单/投影/ACL 映射维护）、`V5__mes_lot.sql`（批次主表 + 履历表 + `mes_work_order.qty_lot_assigned`）；`sys_outbox` 由 `cim-mq-starter` 自建，不重复建表。Flyway 应用后不可改号、不可改已应用脚本——新增字段一律走新迁移号；种子/字典数据不写在迁移脚本里（走 `SeedUnit` 或 Java 种子）。

本地 dev / MQ 未装配时的演示数据由 `DemoSeed` 提供：`MdProductDemoSeed`（PRODUCT 投影）、`MdFlowDemoSeed`（FLOW 投影）、`MesOrderDemoSeed`（ERP 演示单 + 工单 + 本地草稿）、`MesLotDemoSeed`（演示批次），均通过领域服务/投影消费入口写入，幂等且不绕过守门。

### 3.6 `mes_lot` / `mes_lot_event`（批次与履历，P0）

| 组 | 字段 | 说明 |
| --- | --- | --- |
| 身份 | `lot_no`（唯一、**创建后不可改**）、`lot_type` | PRODUCTION / ENGINEERING / MONITOR / DUMMY；后两类不计良率与产能 |
| 归属 | `work_order_id`、`work_order_no`、`product_order_no` | 只持 ID 不建 JPA 关联；单号快照便于反查，可变归属留给 P2 关系表 |
| 工艺锚点 | `product_code`、`product_version`、`flow_code`、`flow_version`、`current_operation_code` | 从工单继承，不复制 MDS 配方全文；当前工序 P1 启用 |
| 数量 | `qty`（片数）、`uom`、`qty_completed`、`qty_scrapped`、`carrier_id`、`slot_count` | 片数是半导体批次核心数量单位 |
| 时间 | `scheduled_start_at/end`、`released_at`、`completed_at`、`cancelled_at` | 排程窗口必须落在工单窗口内 |
| 状态 | `status`、`hold_reason`、`cancel_reason`、`quality_result` | 原因码走字典，禁止自由文本驱动状态 |
| 谱系 | `parent_lot_id`、`genealogy_root_id` | P0 只留列不写；Split/Merge 时写 |
| 来料 | `incoming_lot_no`、`material_lot_no`、`remark`、`source_payload_ref` | 上游批次追溯与溯源引用 |

`mes_lot_event`：`lot_no`、`event_type`（CREATE/RELEASE/CANCEL/COMPLETE/SPLIT/MERGE）、`from_status/to_status`、`qty_delta`、`reason_code`、`operator_id`、`occurred_at`、`trace_id`。**只追加、不更新、不删除**——这是「Lot 历史上发生过什么」的唯一事实源。

工单新增派生账 `qty_lot_assigned`（≤ `qty_released`）：创建批次记正、作废批次记负，由 `WorkOrderService.recordLot` 单点回写，杜绝并发超建。

### 3.7 `mes_npw_source_lot`（NPW 片源库存账，P0）与 Lot 单表分流

`mes_lot` 加 `lot_class`（PRODUCT / ENGINEERING / NPW）作为第一分流维度；原 `work_order_id/work_order_no/product_order_no/product_code/flow_code` 放宽为可空（NPW 不挂工单）。NPW 专属字段：`npw_type`（MONITOR / FURNACE_MONITOR / SEASON / DUMMY / SOURCE）、`source_lot_no`、`npw_stage`（PREPARE / WAIT_INUSE / IN_USE / AFTER_INUSE / AFTER_RECYCLE / SCRAPPED）、`trigger_type`、`requester`、`purpose`、`equipment_id`、`chamber_id`、`recipe_id + recipe_version`、`monitor_result`、`measurement_ref`、`reused_count/recycled_count/max_*_count`、`downgrade_from/to`、`qty_available`、`in_use_at/recycled_at`。其中复用阈值与再生降级字段**先留列不驱动状态**。

`mes_npw_source_lot`（轻量片源库存账）：`source_lot_no`（唯一、创建后不可改）、`npw_type`、`wafer_grade`（膜种）、`qty_total/qty_available`、`uom`、`bank`（WAIT_INUSE / AFTER_INUSE / AFTER_RECYCLE）、`carrier_id`、`slot_count`、`status`（AVAILABLE / EXHAUSTED / HOLD）。建批扣减、取消归还均对片源加写锁，实现「Σ NPW Lot.qty ≤ 片源 qty_available」守恒；不持有工单与生产订单，不回传 ERP。

---

## 4. 状态机与业务规则

### 4.1 Product Order

```
DRAFT ──确认──> CONFIRMED ──首张工单开工──> IN_PROGRESS ──全部完工且数量核对──> COMPLETED ──> CLOSED
  │                 │                          │
  └──取消──> CANCELLED                       ├──HOLD（可恢复）
                                             └──CANCELLED（仅当全部工单未开工）
```

- ERP 下发默认落 `RECEIVED`，按配置 `cim.mes.orders.auto-confirm`（默认 true）自动转 `CONFIRMED`；关闭时进入人工确认队列（待确认 B）。
- **只有 CONFIRMED 可拆工单**；`IN_PROGRESS` 后不允许原地改数量/交期，ERP 变更以更大 `external_version` 表达"追加/变更"，进入变更流程并产生工单调整记录，不做静默覆盖。
- 版本单调：同一 `(external_system, external_order_no)` 只接受 `external_version > 本地版本`；重复/旧版本返回 SKIPPED，不报错、不重试。

**草稿编辑与来源只读（用户裁决）**：
- 本地 `DRAFT` 订单可编辑（`ProductOrderService.updateLocal` + `PUT /product-orders/{orderNo}`，权限 `mes:product-order:update`）；`copyIntent` 是本地创建/编辑/ERP 更新共用的同一段意图拷贝，无第二套逻辑。
- ERP 下发的订单**一律不可在 MES 编辑**（来源判断在领域服务，返回 2004 + `mes.biz.order.erpReadonly`）；已确认/在制/完工属于执行事实，改动必须走状态机动作，不开放原地编辑。
- 前端「编辑」按钮仅对 `source=LOCAL && status=DRAFT` 显示；后端守门是权威，前端只做体验。

**产品选择来源（用户裁决）**：
- 建单表单的 `productCode` 不是自由文本，而是从 MDS `PRODUCT` 域投影中 `state=ACTIVE`（MDS `enabled=true`）的产品下拉选择；选中后带出产品描述快照。
- 跨 AP 只读本库投影（`GET /available-products`），**不 HTTP 直调 MDS**；MDS 侧在产品 create/update/delete 时经 outbox 发 `MD_RELEASED(domain=PRODUCT)`，MQ 未装配时本地 dev 由 `DemoSeed` 提供演示产品。
- Step（路线内工序实例 `CimFlowStep`）属工艺路线建模层，不在生产订单上出现；订单只引用产品编码 + Flow（拆工单时按 ACTIVE Flow 投影校验），不携带工序明细。

### 4.2 Work Order

```
CREATED ──排程──> SCHEDULED ──发工──> RELEASED ──开工──> RUNNING ──末道工序合格──> COMPLETED
   │                 │                  │                │
   └─────────────────┴──────────────────┴────────────────┴──> HOLD / CANCELLED
```

- 发工前必须校验：Flow 投影存在且状态 ACTIVE、Site 范围匹配、产品版本匹配、工单数量不超过订单待拆数量。
- **数量守恒（用户裁决）**：所有未撤销工单的 `qty_planned` 累计不得超过 `ProductOrder.qty_ordered`；拆单时对订单聚合加写锁，杜绝并发超拆。工单撤销后其占用数量同事务退回订单（`qty_assigned -= qty_planned`）；最后一张撤销后订单从 `IN_PROGRESS` 回到 `CONFIRMED`，可重新拆分。
- **排程窗口（用户裁决）**：工单计划开工/完工时间必须成对、开始早于结束，且完整落在订单 `planned_start_at` ~ `planned_end_at` 内；订单没有计划窗口时不允许排程（交期不等于排程窗口）。
- **撤销边界**：COMPLETED/CANCELLED 或已有合格/报废数量的工单不可撤销；RELEASED/RUNNING 但未完工的工单可撤销并回退占用。HOLD/CANCEL 原因码来自 MDS 字典投影；返工/报废走执行事务，不在订单层直接改数。
- 未确认项：P0 由人工创建/拆分工单；自动拆分（按数量/Flow/批次/设备能力）放 P2（待确认 D）。

### 4.3 Lot（批次）

```
CREATED ──发放──> RELEASED ──执行层流转──> RUNNING ──全工序完成──> COMPLETED
   │                  │                       │
   └──────────────────┴─────作废───────────────┴──> CANCELLED（终态）
                      ↕ HOLD（OCAP 冻结，可解除回 RELEASED）
```

- **建批条件**：工单必须已发工（`RELEASED`/`RUNNING`）；`Σ 未取消 Lot.qty ≤ WO.qty_released`，对工单聚合加写锁后校验；数量必须为正。
- **排程窗口**：批次计划起止必须成对、开始早于结束、完整落在工单排程窗口内；工单无排程窗口时不允许批次排程（发工窗口不是排程窗口）。
- **作废语义（用户裁决）**：只有未产生合格/报废数量的 `CREATED/RELEASED/RUNNING/HOLD` 批次可作废；同事务 `WO.qty_lot_assigned -= Lot.qty`，状态置终态 `CANCELLED`，追加不可篡改的 CANCEL 事件。**不物理删除、不回到 CREATED**——已经发生过的事实不能因为一次点击被抹掉。
- **工单守门**：存在未作废批次的工单不可撤销（`mes.biz.workOrder.activeLots`），先撤销批次再撤销工单，避免两级占用账互相打架。
- P0 只做人工建批 / 发放 / 作废；Split/Merge 谱系、单片级追溯、设备合批 Batch 均留 P2。

### 4.4 NPW 批次（非产品片，独立链）

- **建批条件**：与工单链完全独立——片源批次必须 `AVAILABLE`，`Σ 未取消 NPW Lot.qty ≤ 片源 qty_available`，对片源加写锁后校验；不挂工单、不占生产订单数量、不回传 ERP。
- **生命周期阶段**：`PREPARE → WAIT_INUSE → IN_USE → AFTER_INUSE`，之后按复用次数阈值决定直接复用或进入 `AFTER_RECYCLE / SCRAPPED`。本轮只落 PREPARE/WAIT_INUSE/IN_USE 与 SCRAPPED 的留痕，阈值判定与再生降级留 P2。
- **作废语义（用户裁决）**：仅 `CREATED`（尚未发放到机台）且无完工/报废数量的 NPW 批次可取消；同事务 `片源.qty_available += Lot.qty`，置终态 `CANCELLED`，追加 CANCEL 事件。**已进入 IN_USE 不可取消**——机台上真实发生过的事实不能抹掉。
- 与产品批次共用 `mes_lot` 表、`lot_no` 生成、载具字段、`mes_lot_event` 履历与 API 范式，但权限、页面与数量账独立（`mes:npw-lot:*`）。

---

## 5. ERP → MES：防腐层与入站事件契约

### 5.1 包结构与依赖

```
com.cim.mes.server.order
├── domain/        ProductOrder, WorkOrder, ProductOrderService, 状态机, 仓储接口
├── application/   本地 API Controller → Command → domain（唯一写入口）
└── interfaces/erp/
    ├── ErpOrderMessage        // 线缆 DTO：ERP 字段名/枚举/时间格式，禁止出现在 domain
    ├── ErpOrderTranslator     // 翻译 + 边界校验 + 映射查表；只翻译，不放业务规则/编排
    ├── ErpCodeMappingAccess   // 领域端口，映射表实现放在 infrastructure
    ├── ErpOrderIngestListener // @MqListener 入口：反序列化→翻译→调用领域服务→异常处理
    └── ErpOrderOutboxBridge   // 出站事件 → ERP DTO（ERP adapter 消费）
```

**ACL 职责边界（依据见 §10）**：只做①协议/字段翻译 ②边界校验与清洗 ③编码映射 ④关联 ID 透传与结构化日志；**不写业务规则、不做流程编排、不决定订单状态语义**。业务规则一律在 domain。

### 5.2 事件契约

| 项 | 值 |
| --- | --- |
| topic | `erp.product.order.changed` |
| type | `ERP_PRODUCT_ORDER_CHANGED` |
| aggregateType | `ERP_PRODUCT_ORDER` |
| aggregateId | `{externalSystem}:{externalOrderNo}:{lineNo}`（稳定分区键，保证同一订单行顺序） |
| version | ERP 变更序号（long，单调递增）；无序号时用 `occurredAt` 毫秒，但需 ERP 保证不回退 |
| payloadType | `ErpOrderMessage`（MES 自己持有的线缆 DTO，两边各持各的类） |
| headers | `tenantId` / `siteCode` / `traceId` / `sourceSystem` / `schemaVersion` |

载荷最小集：`externalSystem`、`externalOrderNo`、`externalLineNo`（缺省 1）、`externalVersion`、`orderName`、`productExternalCode`、`productVersion`、`productDescription`、`plantExternalCode`、`qty`、`uom`、`dueAt`、`plannedStartAt`、`plannedEndAt`、`priorityExternal`、`action`（UPSERT / CANCEL）、`occurredAt`。其中 `orderName/productVersion/productDescription` 是自由文本/版本串，不做编码映射，翻译器收敛后透传；`dueAt/plannedStartAt/plannedEndAt` 兼容 ISO-8601 与本地时间串，解析为 UTC。**不传** BOM/工艺全文、ERP 内部 ID 链、成本/价格字段。

### 5.3 幂等、顺序与失败处理

1. 三层去重：`event.id`（框架 IdempotencyStore）→ 唯一键 `(external_system, external_order_no, external_line_no)`（业务幂等，行号缺省 1）→ `externalVersion` 单调门（防乱序回退）。
2. 业务写入与幂等/去重记录**同事务**；成功才 ack，失败走 `negativeAcknowledge()` → 框架重试 → 死信（沿用 `cim-mq-starter` 既有机制）。
3. 翻译失败（未知枚举、缺必填、映射缺失）与业务冲突（状态不允许、数量越界）**不重试**：写 `mes_order_inbox`，记录 `error_code`，人工修复后按 case 重放。参数错误重试多少次都不会成功。
4. `schemaVersion`：新增字段必须可选；改语义/删字段用新 type（`ERP_PRODUCT_ORDER_CHANGED_V2`）并保留旧 type 一段时间；消费端容忍未知字段。
5. 若 ERP 只能提供 HTTP：要求 ERP 侧适配器转成事件；**不在 MES 开内部写接口给 ERP**（待确认 E）。

### 5.4 可观测

`cim.orders.acl.translations{result}`、`cim.orders.ingest{result=created|updated|skipped|conflict}`、`cim.orders.outbox{type}`（复用 `MetricsPort` → Micrometer）；`traceId` 全链路透传；翻译失败写结构化日志并关联 inbox case；死信与 inbox 积压要告警。

---

## 6. MES → ERP：出站回传

- 状态/数量变化时，在**同一本地事务**内写领域表 + `OutboxIntegrationEventPublisher.publish(event)`；MQ 未装配时按现有范式 no-op（不注册 NoOp bean，消费端 `ObjectProvider`）。
- topic `mes.product.order.status` / `mes.work.order.status`；type `PRODUCT_ORDER_STATUS_CHANGED` / `WORK_ORDER_STATUS_CHANGED`；aggregateId 为 MES 单号；payload 含外部单号、状态、数量、时间、事件版本。
- 回传翻译由 ACL 完成；ERP 侧 adapter 决定是否转成它的入库/报工事务。MES 不等待 ERP 回执作为本地状态前提（B 失败不回滚 A，符合 `api-convention` §8.3）。
- 对账（P3）：按 `externalOrderNo` 定时核对 MES 状态/数量与 ERP 回执，差异进 inbox；跨实体一致性靠对账，不靠强行全局顺序。

---

## 7. 需要维护的内容清单（落地时的检查表）

| 类别 | 具体要维护的东西 | 位置/形态 |
| --- | --- | --- |
| 术语与口径 | Product Order / Work Order / Lot 的定义、中英对照、与 ERP 单据的对应 | 本文 + 术语表 |
| 主数据映射 | ERP 物料/工厂/工作中心/单位/优先级/原因码/Flow ↔ MDS 与 MES 编码 | `mes_erp_code_mapping` + 维护页（P2） |
| 编码规则 | `order_no` / `work_order_no` / 待办 case 号前缀、日期、序列 | MES 本地可配置规则；复用 MDS 命名规则投影（P2） |
| 状态字典 | 订单/WO 状态、允许动作、HOLD/取消原因码 | 领域枚举 + MDS 字典投影 + i18n |
| 数量不变量 | 订单→工单→批次三级数量守恒、完工推进规则、取消逐级回退 | domain service 单测覆盖 |
| 领域表与索引 | 7 张领域表（含批次、履历与 NPW 片源库存账）+ 唯一/查询索引；双方言 V2–V6 | `db/migration/{h2,mysql}` |
| 事件契约 | topic/type/字段/headers/版本语义/幂等键/兼容策略 | 本文 §5.2 + 契约测试 |
| 权限与菜单 | `mes:product-order:view/create/update/confirm/cancel`、`mes:work-order:view/create/release/complete/cancel`、`mes:lot:view/create/release/cancel`、`mes:npw-lot:view/create/release/cancel`、`mes:order-inbox:view/resolve` | `MesPermissions` + `MesConsoleCatalog` |
| 前端 | 生产订单页、工单页、批次页、NPW 批次页、ERP 待办页；API client、类型、zh/en 译文 | `web/src/pages/*.tsx`、`lib/api.ts`、`types.ts`、`lib/i18n/messages.ts`；菜单驱动路由，App.tsx 不改 |
| 错误码 | `order.*` / `acl.*` 用户可见错误必须 `BizException.of(code,key,args)` + 消息表注册 | `MesConsoleCatalog.texts()` + i18n 消息表（SYSTEM scope） |
| 种子 | 新菜单/权限/译文进 `mes-console` 种子，`dependsOn=platform-permission-catalog`；演示批次 `mes-lot-demo` 依赖 `mes-order-demo`；NPW 演示片源与批次 `mes-npw-demo` 依赖 `mes-console` | `MesConsoleSeedService`、`MesLotDemoSeed`、`MesNpwDemoSeed`（无需改编排） |
| 配置 | `cim.mq.*`（当前 dev `enabled=false`，生产按 example 开）、`auto-confirm`、`sourceSystem` 白名单、topic 映射 | `application.yml` / `application.yml.example` |
| 可观测与对账 | 三个指标、死信告警、inbox 积压告警、日对账任务 | Micrometer + 定时任务（P3） |
| 测试 | 状态机、ACL 翻译（含未知枚举/缺字段/版本回退）、幂等并发、事件 JSON 兼容、包边界棘轮 | `src/test`，测试基线需重新确认 |
| 模块 SPI | 若新增多个域，建 `MesDomainModule` 自声明，避免 `MesConsoleCatalog` 单体膨胀 | 框架层伴随改动（建议） |

---

## 8. 分期落地与验收

| 阶段 | 范围 | 验收 |
| --- | --- | --- |
| **P0 领域骨架** | 领域模型 + 状态机 + `V2/V3` + 本地创建/查询 API + 菜单/权限/i18n + 前端 2 页 + 单测 | MES 内可创建生产订单、人工建工单；数量守恒与非法状态被拒 |
| **P1 ERP 入站** | ACL + 入站事件契约 + 幂等/版本单调（含行号）+ inbox + `V4` + 映射表 + 前端待办页 | 重放同一事件不重复建单；旧版本被跳过；坏报文进 inbox 可重放 |
| **P2 执行联动** | 工单自动拆分 + MDS Flow 投影校验 + WIP 记账 + 出站回传 + 映射维护页 | 工单发工前校验 ACTIVE Flow；关键状态变更可靠回传 ERP |
| **P3 运营** | 对账/重放、死信治理、多 ERP translator 注册、运营看板 | 差异可发现可处理；新增一套 ERP 不改领域层 |

**每阶段都必须**：平台依赖变更后 install + 业务 ap `clean package`；棘轮扫包边界；双方言迁移；种子按 `SeedUnit` 编排（禁新 `ApplicationRunner`）；前端 `tsc` 与 `vite build` 通过。

---

## 9. 裁决记录（2026-12-02 已确认）

| # | 问题 | 最终裁决 | 影响 |
| --- | --- | --- | --- |
| A | 术语口径 | **统一为 `ProductOrder`**（中文"生产订单"，语义对齐 ERP Manufacturing/Production Order） | 表/接口/菜单/事件统一用词 |
| B | ERP 下发确认方式 | **自动确认**（`auto-confirm=true`），翻译校验通过即 CONFIRMED；异常进 inbox | 无需人工逐单确认 |
| C | 生产订单粒度 | **订单行粒度**：P0 一张订单一个产品，表上保留 `external_line_no` 并纳入幂等键；将来 ERP 多产品按行发多条事件，不改表、不加兼容层 | 幂等键 `(external_system, external_order_no, external_line_no)` |
| D | 工单产生方式 | **P0 人工建工单**，自动拆分放 P2 | P0 范围 |
| E | ERP 只能提供 HTTP | **默认接受**：由 ERP 侧 adapter 转成事件；MES 不开内部写接口给 ERP | 集成边界保持纯粹 |
| F | 出站回传粒度 | **默认只回传状态+数量**（P2），不含工序明细 | 载荷与对账粒度 |
| G | 批次建模层级 | **Lot（逻辑批次）**，不是设备合批 Batch | 建 `mes_lot` + `mes_lot_event`；Batch 留 P2 |
| H | 批次创建时机 | **工单发工后人工建批** | 数量从 `WO.qty_released` 占用，不自动拆 |
| I | 批次取消语义 | **状态作废留痕**（CANCELLED + 履历 + 数量回退） | 不物理删除、不回到 CREATED |
| J | NPW 批次建模 | **单表 `lot_class` 分流**（PRODUCT / ENGINEERING / NPW），不另起 `mes_npw_lot` 表 | 共用 `lot_no`、载具、履历与 WIP 基础设施；`work_order_id` 等改可空 |
| K | NPW 建批范围 | **人工建批 + 取消**，引入轻量片源批次库存账（`mes_npw_source_lot`）承载数量守恒 | 不挂工单、不占生产订单数量、不回传 ERP；复用阈值/再生/降级与自动触发留后续 |
| L | NPW 取消语义 | **留痕作废 + 数量回退片源**：仅 CREATED 可取消，置 CANCELLED + 追加 CANCEL 履历 + 同事务归还片源可用片数 | 已发放至机台（IN_USE）或已有完工/报废数量不可取消 |

> 本轮实现范围：P0 + P1 + 批次 P0（建批/发放/作废/履历）+ NPW 批次 P0（人工建批/发放/作废/片源库存账）；P2（自动拆分 / Split-Merge 谱系 / WIP 记账 / 出站回传 / 映射维护页 / NPW 复用阈值与再生降级 / RTD-EAP 自动建批）与 P3（对账 / 多 ERP adapter）按分期后续推进。

---

## 10. 行业依据（术语与模式的交叉验证）

### 10.1 NPW 建批的行业调研（2026-12-02）

| 与非网《生产晶圆和非生产晶圆的区别》、CSDN DevPress《半导体 PW 和 NPW 小知识》、TrueSight（Season/Monitor 分类） | NPW（Non-Product Wafer）口径：Monitor 控片 / Season 暖机片 / Dummy 挡片，不直接参与产品制造与销售；ENG 工程片属试产验证，不并入 NPW | 决定 `lot_class=NPW` 与 `PRODUCT/ENGINEERING` 三分，不因"都不出货"而合并 |
| 珂阳科技 cvMES 产品文档 | NPW 分 Dummy / Furnace Monitor / Monitor / Season 四类，配标准 Main Flow 与 In Use 管理，支持 Split / Merge / Recycle / Downgrade / Reuse，Manual / Auto 双模式 | 决定 `NpwType` 分类与 `NpwStage` 阶段口径；本轮只做 Manual 建批，循环留后续 |
| 赛美特专利 CN117829524B（NPW 自动化管理） | Prepare → InUse → Recycle 三阶段；WaitInuseBank / AfterInuseBank / AfterRecycleBank 记录编号/种类/加工次数/再生次数；加工次数未超复用阈值回待用仓，超阈值走再生，再生达阈值降级或报废；MES+EAP+RTD 协同 | 决定片源批次库存账与复用/再生字段先留列；阈值判定与自动流转留 P2 |
| 专利 CN202111573005（非产品片管控）、JP2008198842A（NPW 循环运营） | monitor source lot 走专用 source flow 到 foruse 站点后按机台拆批建 monitor lot；按 wafer ID / 膜种 / 优先顺位从待用保管批次抽片 | 决定「建批入口独立、从片源拆批」而非从工单拆；机台/腔体/配方为建批字段 |
| 魁鲸科技（芯片行业项目管理） | PROD / ENG / Pilot / NPW 必须分开统计，否则看板只显示在制很多却说不清交期归属；NPW 不计产品出货与产品成本 | 决定 NPW 不回写 PO/WO、不回传 ERP，权限与页面独立 |

### 10.2 通用架构与集成依据

| 依据 | 采纳点 | 备注 |
| --- | --- | --- |
| IEC 62264 / ISA-95 Part 1、3、4 | L4（ERP，天/周）与 L3（MES，分钟/班次）分工；Production Schedule/Request、Work Order、Work Master、Work Directive（工作指令是工作母版副本 + 特定工单信息）；Work Schedule/Performance | 标准给**语义词典**，不给实现；Part 5 的 B2MML 是交换语法，本项目不引入 XSD，只借鉴语义对齐 |
| MESA-10（MES 从工单下达到成品入库的活动边界） | 工单是 MES 执行主线；MES 负责过程追踪而非资源计划 | 与 L3/L4 分层互相印证 |
| Microsoft Azure Architecture Center：Anti-Corruption Layer pattern | ACL 只做两个模型的翻译；边界做输入校验/清洗；不放业务规则或编排；用关联 ID + 结构化日志做可观测；可同步也可事件驱动 | 直接决定 §5.1 的包职责边界 |
| Transactional Outbox + Idempotent Consumer + Schema Evolution 实践 | 业务写入与事件同事务；至少一次投递下靠业务键唯一约束 + 版本单调收口；按业务主键分区保序；新字段可选、重大变更换 type；死信/积压告警 | 与本项目 `cim-mq-starter`、`mds-mes-integration-design.md` 既有裁决一致 |

> 严谨性说明：标准条款（IEC 62264 / ISA-95）请以正式标准原文为最终依据；以上公开资料仅用于术语交叉验证与模式选型，不作为规范原文引用。
