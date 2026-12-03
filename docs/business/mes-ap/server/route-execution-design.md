# MES 路线执行引擎（Route Execution）设计

> 状态：**评审稿**（需求先行流程：已裁决方向与范围，本文档为可指导开发的实现设计）
> 关联：`product-order-work-order-design.md`（订单域）、`carrier-management-design.md`（载具域）、`mds-mes-integration-design.md`（集成事件）
> 业务规则基线：`.workbuddy/rules/mes-order-domain-rule/rule.md`（维护边界 + P2 备忘）

---

## §0 架构定位与裁决

### 0.1 四项已确认裁决（2026-12-03 用户拍板）

| # | 裁决项 | 结论 |
|---|--------|------|
| D1 | 事务粒度 | **四段事务**：MoveIn / TrackIn / TrackOut / MoveOut，与设备、载具显式绑定 |
| D2 | P1 范围 | **最小闭环**：线性推进 + Hold/Release 分权 + 良废分账 + 履历五要素；分支/返工/Q-time/步末钩子留 P2 |
| D3 | Flow 图获取 | **结构化投影**：MDS 发布结构化图事件，MES 建 Flow 执行投影表；Lot 持 `flowCode + flowVersion` 轻量引用（不做快照实例化） |
| D4 | WO 状态 | **同期落地 P2 备忘第 1 条**：WO 状态改为 Lot 状态聚合投影，人工只做确认 |

### 0.2 域归属

- 新建 **`com.cim.mes.server.execution`** 执行域。订单域规则已裁决「工艺路线主定义（只读锚点）」不进订单域——执行推进是新域能力，不挂在 `order` 包。
- 执行域消费：Flow 图投影（来自 MDS）、Lot（订单域）、载具状态（载具域，只读校验）。
- 执行域不负责：派工（Dispatch）、AMHS 搬运、EAP 设备通讯、设备状态域（均 P2/范围外）。

### 0.3 与 MDS 的分工（SEMI 分层口径）

- **MES 持业务真相**：哪批在哪一步、下一步去哪、该用什么配方（来自 Flow 投影）。
- **设备侧持物理真相**（P2 设备域/EAP）：实际在什么设备上加工、实际参数——P1 以人工报工承载，TrackOut 记录操作员录入的证据。

---

## §1 行业对标结论（方案依据）

对标 SEMI E81/E105 CIM Framework、Siemens Camstar（Opcenter Execution Semiconductor）、IBM SiView、Applied FACTORYworks 的通行建模：

1. **四层对象模型**：Specification（版本化路线主数据）→ Process Flow（有向图）→ Lot 执行上下文 PFC（当前步骤指针）→ Move 事务链（append-only 履历）。本项目 MDS Flow 已是第一、二层的完整实现；本设计补第三、四层。
2. **PFC/PFI 解耦**：状态指针（记录 Lot 在哪一步）与路径探查（预看下一步）分离。P1 的 PFI = 「下一 PROCESS/INSPECT 节点」的只读预览。
3. **版本治理**：已发布版本不可原地改，变更走新版本。MDS Flow 已实现（`copy` 语义：冻结/生效版本改动一律复制为 versionNo max+1 的新版本，activate 时同族旧 ACTIVE 自动转 FROZEN）——因此 **Lot 的轻量引用 `flowCode+flowVersion` 与「路线版本快照」等效**，无需快照实例化表。
4. **TrackIn 校验链固定顺序**：批次属于本步 → Lot 状态/Hold → 路线生效 → 设备 →（P2：Recipe 解析、物料、Q-time、资质）。
5. **TrackOut = 交证据**：设备、腔体、Recipe 版本、关键参数、良/废数量——缺一项追溯不完整（即履历五要素）。
6. **返工 = 受控支路 + 历史追加**，绝不回退指针（P2）。
7. **WO 状态是 Lot 数据的投影，不是输入**（P2 备忘第 1 条，本期落地）。

---

## §2 领域建模

### 2.1 新迁移 V8（双方言）三张表 + mes_lot 加列

#### `mes_flow_step`（Flow 图节点投影）

| 列 | 类型 | 说明 |
|----|------|------|
| id | varchar(36) PK | |
| flow_code | varchar(64) notnull | 路线编码 |
| flow_version | bigint notnull | 路线版本号（MDS versionNo） |
| step_id | varchar(64) notnull | MDS 节点 nodeId |
| step_no | int notnull | 步序（推进顺序基准） |
| step_type | varchar(16) notnull | START/END/PROCESS/INSPECT/REWORK/DECISION/SUBFLOW/SPLIT/MERGE |
| step_code / step_name | varchar(64/128) | 编码/名称 |
| operation_code | varchar(64) | 工序编码（Lot 指针对齐字段） |
| recipe_ref | varchar(128) | 配方引用（TrackIn 预览） |
| equip_type | varchar(64) | 设备类型约束 |
| hold_point | boolean | 步末自动 Hold 点（MDS holdPoint） |
| qtime_min / qtime_max | int | Q-time（P1 只投影不执行） |
| tenant_id / created_at / updated_at | | 审计 |

UK：`(flow_code, flow_version, step_id)`；索引 `(flow_code, flow_version, step_no)`。
**所有版本投影永久保留**（不随 DISABLED 删除）——在制 Lot 按自己的 `flowVersion` 精确取图，实现「旧批旧路线」。

#### `mes_flow_edge`（Flow 图边投影）

`id / flow_code / flow_version / from_step_id / to_step_id / edge_type(MAIN/PASS/FAIL/REWORK) / condition_expr`。
UK：`(flow_code, flow_version, from_step_id, to_step_id, edge_type)`。
P1 只读不消费（分支执行留 P2）；投影全量收，为 P2 免改契约。

#### `mes_lot_step_hist`（Move 事务链履历，append-only）

| 列 | 说明 |
|----|------|
| id / lot_id / lot_no | 批次锚点 |
| step_no / operation_code / step_name | 事务发生时的步骤 |
| event_type | MOVE_IN / TRACK_IN / TRACK_OUT / MOVE_OUT / HOLD / RELEASE / AUTO_HOLD |
| eqp_id / chamber_id | 五要素之设备/腔体 |
| recipe_id / recipe_version | 五要素之配方 |
| user_id | 五要素之操作员 |
| param_json | 五要素之参数（TEXT，JSON 数组 [{key,value}]，可空） |
| qty_good / qty_scrap / scrap_reason | TrackOut 数量分账 |
| occurred_at / tenant_id | 时间 |

**只追加不更新不删除**（行业铁律：报工/过站不可物理删除）。

#### `mes_lot` 加列（双方言 ALTER）

| 列 | 说明 |
|----|------|
| step_state | varchar(16)：IDLE / TRACKED_IN（TrackIn 后、TrackOut 前） |
| track_in_eqp_id / track_in_chamber_id | TrackIn 时的设备/腔体（TrackOut 校验一致性 + 履历默认值） |
| track_in_at | TrackIn 时间 |

已有列复用：`flowCode/flowVersion`（路线引用）、`currentOperationCode`（执行指针）、`qtyCompleted/qtyScrapped`（汇总账）、`equipmentId/chamberId/recipeId/recipeVersion`、`holdReason`。

> **版本锚点口径统一（实现期裁决）**：`Lot.flowVersion`（继承工单）必须对齐 Flow 图投影的 MDS `versionNo`（业务版本，同 flowCode 只 activate 一次故唯一），**不是** MD 投影的 `@Version`（乐观锁，编辑即递增）——工单建单时优先取图投影最新版本，图投影缺失时降级用 MD 投影 mdsVersion。否则 Flow 主数据编辑保存后 @Version 递增，建单锚点与图版本错位导致取不到图。

### 2.2 执行指针与推进语义（PFC）

- **指针**：`Lot.currentOperationCode` 升级为执行指针语义——「Lot 当前所在（或已完成待移出）的工序」。配合 `stepNo` 定位：推进时取 `mes_flow_step` 中 `flow_code+flow_version` 匹配、`step_no > 当前 stepNo` 的最小 `step_type IN (PROCESS, INSPECT)` 行。
- **PFI 只读预览**：查询接口返回当前步 + 下一站（不推进指针），供执行工作台与 P2 派工复用。
- **不支持的图形态（P1 明确守门）**：目标步计算遇 `DECISION / REWORK / SPLIT / MERGE / SUBFLOW` 节点拦截时（即线性链断裂），MoveOut 报 2004「P1 不支持该路线形态」——**投影照收，执行时守门**，避免投影侧做形态校验造成误拒。

### 2.3 实体与仓储（照载具域范式）

- `MesFlowStep` / `MesFlowEdge` / `MesLotStepHist`（JPA 实体）+ Repository。
- `MesLotStepHistRecorder`：履历单点追加（照 `MesCarrierEventRecorder` / `LotEventRecorder`）。
- `MesLotRepository` 新增 `findForUpdateById`（PESSIMISTIC_WRITE）——**执行事务一律写锁读 Lot**（数量账/指针变更，延续订单域写锁纪律；锁序：Lot→载具（如涉及），与订单域 PO/WO 锁无交叉环）。

---

## §3 集成契约：`mds.flow.changed`

### 3.1 MDS 侧发布器

- 新建 `FlowGraphEventPublisher`（照 `CarrierSpecEventPublisher` 范式：ObjectProvider no-op、业务事务内 outbox、序列化失败 fail-fast 回滚）。
- **新独立主题 `mds.flow.changed`**——结构化图载荷专属，不污染通用 `MD_RELEASED` 契约（对齐载具域裁决：阈值字段走独立主题）。
- 发布时机与载荷：

| 触发 | state | 载荷图内容 |
|------|-------|-----------|
| FlowAdminService.activate 成功 | ACTIVE | steps[] + edges[] 全量（解析产物，非 XML） |
| FlowAdminService.disable 成功 | DISABLED | 空 steps（下游按 state 处理） |
| create/update/freeze/copy | 不发布 | 仅 UNFROZEN/FROZEN，下游不可见 |

### 3.2 Payload 契约（record，跨域值对象）

```java
record FlowGraphPayload(
    String eventId, String flowCode, Long flowVersion, String state,
    String flowName, String techCode,
    List<StepPayload> steps,      // stepId/stepNo/stepType/stepCode/stepName/operationCode/
                                  // recipeRef/equipType/holdPoint/qtimeMin/qtimeMax
    List<EdgePayload> edges,      // fromStepId/toStepId/edgeType/conditionExpr
    String tenantId) {}
```

- payload 不含 tenant 隔离字段以外的环境信息；header 带 tenantId/triggerRef（照现范式）。

### 3.3 MES 投影消费

- `MesFlowGraphProjectionService`：`@MqListener(topic = "mds.flow.changed", group = "mes-projection")`。
- **幂等三重保险**（照载具投影范式）：
  1. 框架 eventId 幂等；
  2. 业务键 `(FLOW, flowCode, flowVersion)`：同版本重复投递 → 幂等跳过；
  3. `mds_version` 单调门：旧版本事件晚到不覆盖。
- **apply 语义**：ACTIVE → 该 `(flowCode, flowVersion)` 整图替换式落库（先删后插，**必须 `flush()`**——先删后插 UK 冲突坑）；DISABLED → 仅标记（不删行，在制 Lot 仍需读旧版本图）。
- 投影查询接口：`GET /api/v1/mes/execution/flows?flowCode=&version=`（返回图结构，前端画进度）。

---

## §4 四段事务与状态机

### 4.1 Lot 执行状态

```
                  MOVE_IN        TRACK_IN          TRACK_OUT       MOVE_OUT
  RELEASED ──► (step:IDLE) ──► (step:IDLE) ──► (step:TRACKED_IN) ──► (step:IDLE, 指针前移)
     │              │               │                │
     └──────────────┴─────── HOLD（任意时刻，旁路）──┴──► RELEASE → 回原状态
```

- Lot 主状态沿用 `CREATED → RELEASED → COMPLETED`（+ HOLD 旁路）；`step_state` 是步内子状态。
- **首步定位**：Lot 发工后指针为空，首次过站事务（MOVE_IN）内自动定位到 `step_no` 最小的 PROCESS/INSPECT 节点并落库（实现期调整：定位放在首个执行事务而非发工事务，避免订单域反向依赖执行域；RELEASED 后到 MOVE_IN 前的上下文查询用现算首站展示，行为等效）。

### 4.2 事务集与校验链（P1 裁剪）

所有事务：写锁读 Lot → 校验链 → 写账/写履历 →（同一事务）。

| 事务 | 校验链（P1） | 写入 |
|------|--------------|------|
| **MOVE_IN**（进站） | ① Lot=RELEASED 且非 HOLD；② 指针步与请求 operationCode 一致（防错步）；③ Flow 投影存在且该版本可用；④ 载具已绑定（carrierId 非空，状态校验走载具域） | 履历 MOVE_IN |
| **TRACK_IN**（上机） | ① ①-④ 同上；② 设备必填（eqpId 非空；存在性/Qual 校验留设备域 P2）；③ Flow step.recipeRef 提示性回显（不强制校验，P2） | `step_state=TRACKED_IN`、track_in 三列、履历 TRACK_IN（recipe 取投影 recipeRef 缺省，可人工覆盖） |
| **TRACK_OUT**（下机） | ① step_state=TRACKED_IN；② 报废需 scrap_reason；③ **报废累计 ≤ 批次总量**（数量分账口径：良品是每步独立的过程量——线性流每步都过全量片，不做跨步累计校验；报废才是累计账，不可恢复损失不得超总量）；④ eqp 取 TrackIn 缓存（履历五要素缺省） | 汇总账 `qtyScrapped` 累加（`qtyCompleted` 在 COMPLETE 时统一置 qty − 累计报废）、履历 TRACK_OUT（五要素+数量）、step_state=IDLE、**holdPoint=true → 同事务履历 AUTO_HOLD + Lot→HOLD**（照载具 BindResult 裁决：置脏类副作用随事务落库，不抛异常） |
| **MOVE_OUT**（出站/流转） | ① step_state=IDLE 且本步已有 TRACK_OUT 履历（防跳报）；② 下一站计算成功（遇不支持节点 → 2004）；③ Lot 非 HOLD | 指针 `currentOperationCode` 前移、履历 MOVE_OUT |
| **HOLD** | 非 COMPLETED/CANCELLED 即可（TrackIn 中亦可）；**任意持有执行权限者** | Lot→HOLD、履历 HOLD（含原因） |
| **RELEASE** | Lot=HOLD；**独立权限 `mes:execution:release`**（授 MES_ADMIN 角色；普通执行权限不可）——Lot-Step 分权（P2 备忘第 4 条） | Lot→RELEASED、履历 RELEASE |
| **COMPLETE** | 指针步为 END 前最后 PROCESS/INSPECT 且本步已报工 | Lot→COMPLETED、`qtyCompleted = qty − 累计报废`（完工量语义） |

> **实现期口径修正（e2e 实测驱动，已实现）**：初稿的「good+scrap ≤ 在制余量」跨步累计校验在线性多步流下自相矛盾（每步报全量 good 会累计超量）。修正为上表口径——良品过程量入履历不入汇总账，报废累计账守门，完工量在 COMPLETE 收口。

### 4.3 与载具域联动

- MOVE_IN 校验 `carrierId` 已绑定（载具域绑定入口不并入执行域，边界与载具设计文档一致）。
- TrackOut 后**不**自动置脏（载具清洗节奏由载具域自身阈值守门驱动，避免两域耦合打架）。

---

## §5 WO 状态投影（P2 备忘第 1 条落地）

### 5.1 投影规则（`WorkOrderService` 内聚实现）

| Lot 事件 | WO 状态投影 |
|----------|-------------|
| Lot release（发工） | RELEASED → **RUNNING**（自动，人工不再置 RUNNING） |
| WO 下全部 Lot 到终态（COMPLETED/CANCELLED） | RUNNING 保持，**人工确认**后 → COMPLETED（对账 ERP 后关单，人工动作保留） |
| 部分 Lot HOLD | 不改 WO 状态（HOLD 是批级事件；P2 可加警示标记） |

- 实现纪律：投影写在 Lot 状态变更的同一事务内（锁序：Lot→WO，与订单域锁序一致，无反向环）；**WO 状态不再提供人工置 RUNNING 入口**（原人工路径删除，不做兼容）。
- ERP 回传不受影响：仍按 WO 状态机事件回传（routes 锚点不变）。

---

## §6 API 设计

统一前缀 `/api/v1/mes/execution`，权限码 `mes:execution:view / mes:execution:operate / mes:execution:release`（operate 含四段事务+HOLD；release 独立）。

| 端点 | 说明 |
|------|------|
| GET `/lots/{lotId}/context` | 执行上下文（当前步/下一站/图进度/step_state）——PFI 预览 |
| GET `/flows?flowCode=&version=` | Flow 投影图（只读） |
| POST `/lots/{lotId}/move-in` | 进站 |
| POST `/lots/{lotId}/track-in` | 上机（body: eqpId, chamberId?, recipeId?） |
| POST `/lots/{lotId}/track-out` | 下机报工（body: qtyGood, qtyScrap?, scrapReason?, paramJson?, recipeId? 覆盖） |
| POST `/lots/{lotId}/move-out` | 出站流转 |
| POST `/lots/{lotId}/hold` · `/release` | 暂停/放行（release 需独立权限） |

错误语义：守门失败 2004（如错步/跳报/不支持形态/数量超报）+ 多语言消息表 `mes.biz.execution.*`；BindResult 式结果承载不适用（执行事务无「拒绝但需落库」场景，holdPoint 自动 Hold 随事务落库即可）。

---

## §7 前端：Lot 执行工作台

- 新页 `ExecutionPage`（菜单挂「载具管理」同级执行组），权限三码接线。
- 主从布局（照 masterDetail 范式）：
  - 左：Lot 列表（状态/指针步/step_state 徽标）；
  - 右：执行面板——当前步信息卡（步名/类型/Recipe 建议/设备建议）+ 下一站预览（PFI）+ **四段事务按钮组（按 step_state 显隐）** + TrackOut 报工表单（良/废/报废原因/参数 KV 编辑）+ Hold/Release 按钮（Release 按权限显隐）+ Flow 进度条（各步打点）+ 履历时间线（`mes_lot_step_hist` 倒序）。
- i18n：`mes.execution.*` zh/en 双语全量键。

---

## §8 种子与测试

### 8.1 演示种子

- `ExecutionDemoSeed`（dependsOn 订单域种子）：① Flow 图投影兜底（照 `MesCarrierDemoSeed` 用 projectionService.apply 落一条 5 步线性 PROCESS 流，与订单域演示 Lot 的 flowCode/flowVersion 对齐）；② 演示 Lot 调整到中段（第 2 步 TRACKED_IN 态）+ 一条已完成闭环 Lot 履历链。

### 8.2 测试用例（`MesExecutionServiceTest`）

1. Flow 投影幂等：重复投递/旧版本晚到/DISABLED 不删行；
2. 首步定位：release 后指针 = 最小 PROCESS 步；
3. 四段事务闭环：MOVE_IN→TRACK_IN→TRACK_OUT（良废分账正确）→MOVE_OUT（指针前移），履历顺序 `containsSubsequence` 断言；
4. 守门：错步 MOVE_IN / 未报工 MOVE_OUT / 超量 TRACK_OUT / 跳过 TRACK_IN 直接 TRACK_OUT / eqp 不一致——均 2004；
5. holdPoint 自动 Hold：TRACK_OUT 同事务 AUTO_HOLD 履历 + Lot→HOLD；
6. 分权：普通执行权限 RELEASE 被拒（403）、release 权限通过；
7. WO 投影：Lot release → WO 自动 RUNNING；无人工置 RUNNING 入口；
8. 图形态守门：DECISION 节点路线 MOVE_OUT 报 2004。

### 8.3 验收口径

- MDS/MES 后端全量测试绿；前端 tsc+vite build 绿；
- IAM 令牌端到端：MDS 建 5 步线性流→activate→MES 投影可见→演示 Lot 四段事务走通全程→WO 自动 RUNNING→COMPLETED 确认→履历完整；
- 菜单/权限码齐全，无旧残留。

---

## §9 P2 范围（本期明确不做）

1. **条件分支边执行**（edge_type=PASS/FAIL/REWORK 消费 + conditionExpr 求值器）；
2. **返工支路**（Rework Route 独立对象 + 循环计数 + 返回点，履历 `①→②→③→④→②→③→④` 语义）；
3. **Q-time 执行**（计时器/超时告警——倾向照载具域「事件驱动免定时器」模式）；
4. **EndOfStepActions 步末钩子**（可配置步末裁决：Hold/FutureHold/改派工）；
5. **设备执行域**（E10 状态机、设备 Qual、设备存在性校验）；
6. **EAP/SECS-GEM 接口**（E30/E40/E87/E94）与 AMHS 搬运联动；
7. 批次 Split/Merge 执行联动（订单域已建模谱系锚点，执行态联动后补）；
8. Lot-Step 级独立 Hold（当前 Hold 是批级）。
