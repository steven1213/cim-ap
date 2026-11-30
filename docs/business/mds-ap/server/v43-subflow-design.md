# V43 设计评审：Step Logical Name + 子流程块复用（流程结构增强）

> 状态：设计评审稿（待拍板后实施）
> 前置：V40–V42 已落地；本轮是 mds-wip-gap-review.md 第 5 节「V43 结构增强」的单独设计轮。
> 范围：评审条目 10（Step Logical Name + 子流程复用）为主，条目 11/12（Reticle 库位、Sorter Job 字典、Wafer Map 模板）为顺带项，见第 6 节。

---

## 1. 现状盘点（先说清楚已经有什么）

### 1.1 子流程引用（SUBFLOW）——骨架已有，缺「上下文解析」

| 已有 | 位置 | 说明 |
|---|---|---|
| SUBFLOW 节点类型 | `CimFlowStep.TYPE_SUBFLOW`（V13） | `flow_ref` 指向目标流程编码 |
| 保存守门 | `FlowAdminService.saveXml` | flowRef 必填 + 目标流程必须存在；非 SUBFLOW 节点禁止带 flowRef |
| 发布守门 | 同上 validate | 目标须 ACTIVE；跨流程引用环 DFS 检测 |
| 克隆/序列化 | FlowAdminService / CanvasXmlSupport | XML `<node flowRef="...">` 全链通 |

**缺口**：`ContextResolver.resolveAll`（生效值解析，MES 消费口径、对比页、产品预览共用）把 SUBFLOW 当**单节点**处理——引用的子流程内部步骤不出现在生效视图里。即：MES 拿到的是「子流程壳」，拿不到「展开后的执行序列」。评审文档里说的「layer 上下文解析」就是这个缺口。

### 1.2 步骤标识——只有画布内标识，缺集成标识

| 已有列 | 语义 | 问题 |
|---|---|---|
| `step_code`（STP010…） | 画布内唯一，前端自动生成 | **随画布重排会变**；非业务语义 |
| `step_name` | 显示名（如「光刻显影」） | 可重复、可随时改，不是标识 |

MES 集成（track in/out、派工、上报、EAP 指令）需要一个**稳定、有业务语义、不随画布重排变化**的步骤标识——即行业里的 Step Logical Name。当前两者都不满足。

### 1.3 流程对比——按 stepCode 对齐，子流程内部不可见

`FlowComparePage` 按 `getEffective` 的 stepCode 对齐逐字段 diff。SUBFLOW 节点只显示「存在性」，两侧子流程内部的差异看不到。

---

## 2. 行业做法对标

**Step Logical Name**（Camstar / Applied SmartFactory / INFICON FabSite 口径）：
- 每个 Process Step 有一个集成标识（Step ID / Logical Step Name），在**工艺路线内唯一**，供 MES 派工、追踪、报表、EAP 使用；
- 与画布/规格里的物理顺序号解耦——路线改版重排时 logical name 保持稳定，历史 WIP 追溯不中断；
- 允许为空（简单路线不用），消费侧回退到物理序号标识；
- **全局唯一不是行业常态**——同一路线族的不同产品路线复用同名逻辑步骤（如各产品路线都有 `LITHO-01`）反而是常规做法；全局组合键 `flow_code + logical_name` 才是集成场景的实际用法。

**子流程复用**（Process Segment / nested route 口径，ISA-95）：
- 上层路线引用子路线（segment）是常态：清洗段、量测段作为可复用块插入多条主路线；
- 执行视角需要**展开后的平面序列**（MES 派工不感知嵌套），但追溯/报表视角需要保留**层级上下文**（哪一步属于哪个子块）——两者都要，不是二选一；
- 嵌套深度实际产线通常 ≤3 层，引擎侧封顶即可。

---

## 3. 设计决策

### 3.1 Step Logical Name（A 件）

**建模**：`cim_flow_step` 加一列：

```
logical_name VARCHAR(128) NULL   -- 步骤逻辑名（flow 内唯一；空 = 消费侧回退 step_code）
UK uk_cim_flow_step_logical (flow_id, logical_name, deleted)
```

**关键口径（拍板点 ①②）**：
- **唯一性 = flow 内唯一**，不做全局唯一（行业常态 + 与 `uk_cim_flow_step_code` 同构）；MES 集成用 `flow_code + logical_name` 组合定位。
- **空值不自动生成**：留空合法，消费侧回退 `step_code`；前端列表/对比页显示时回退。保存时不强制（简单路线可完全不用）。
- **改版稳定性**：logical_name 建后可改（主数据维度允许修正），但变更记 flow_event_hist；不做版本化绑定（MVP 口径，WIP 绑定在 MES 侧记录）。

**全链接线**（改动面）：
1. XML：`<node logicalName="...">` 属性——CanvasNode record 加 `logicalName`、序列化/解析各一行；
2. `CimFlowStep` 实体 + `StepView` + 保存守门（flow 内撞名 409，参数校验阶段做）；
3. `NodeEffective` 加 `logicalName` 字段（不参与 Effective 继承链——它是节点自有属性，非卡控属性，直接透出）；
4. 导入导出（FlowImportService 走 saveXml 自动带上）；
5. 对比页：加 `logicalName` 字段行；
6. 前端画布节点属性面板 + 步骤列表列。

### 3.2 子流程上下文解析（B 件）

**建模：运行时展开，不落库**（与 V41 资格过期判定同一哲学——无定时器、无展开表、历史自洽）：

```
GET /api/v1/mds/flows/{id}/effective?expand=subflow
```

**展开算法**（ContextResolver 内新增静态方法 `resolveAllExpanded`）：
- 遇 SUBFLOW 节点：加载目标流程（须 ACTIVE，与发布守门同口径）→ 递归解析其节点 → 原位展开；
- 每个展开节点带两个新字段：`layer`（1 = 主流程本层，2 = 一层子流程内…）、`parentStepCode`（展开前该 SUBFLOW 壳的 stepCode；多层时是直接父壳，完整路径用 `path` 字段 `A主步/B子步/C孙步`）；
- **防环**：运行时 visited 集合（flow_code 链），命中环即抛业务异常（发布守门已挡，此处兜底）；
- **深度封顶 5 层**（产线实际 ≤3，封顶防配置事故）；
- SUBFLOW 壳节点本身**保留**在展开结果里（type=SUBFLOW、layer 不变），内部步骤跟在后面——消费侧可选择跳过壳或用它做分组锚点；
- 卡控属性解析（Effective 继承链）在子流程内部**独立解析**（子流程自己的 FLOW 级 assign/attr 作用于自己的步骤；产品轴 assign/attr 只匹配主流程 stepId，不跨层注入——MVP 口径，跨层细化属后续增强）；
- stepNo/排序：展开节点按「主流程 step_no + 子层内 step_no」双键排序，保证平面序列与画布语义一致。

**对比页升级**：左/右加载加 `expand=subflow` 开关（默认关=兼容旧行为）；展开模式下 diff 按 `path` 对齐（同 path 不同 flow 才可比）。

**改动面**：
1. `ContextResolver.resolveAllExpanded` + `NodeEffective` 加 `layer/parentStepCode/path`；
2. `FlowController` effective 端点加 `expand` 参数；steps/{stepId}/effective 不动（单节点无展开语义）；
3. 对比页开关 + path 对齐；
4. 前端画布 SUBFLOW 节点属性面板加「展开预览」入口（调 effective?expand=subflow，只读列表）——可选，见拍板点 ④。

**明确不做**：
- 展开结果落库/物化（无消费压力证据，先运行时）；
- 跨层产品轴细化注入（V25 L3 的 stepId 级 assign/attr 不跨 SUBFLOW 层）；
- 子流程内 Q-time 跨边界边（跨壳的 from/to 校验仍限本层，行业也是层内口径）。

### 3.3 顺带项（评审条目 11/12，低风险，随 V43 一起走）

见第 6 节拍板点 ③。

---

## 4. 迁移设计（V43，双方言同文）

```sql
-- A 件：步骤逻辑名
ALTER TABLE cim_flow_step ADD COLUMN logical_name VARCHAR(128) NULL;
CREATE UNIQUE INDEX uk_cim_flow_step_logical ON cim_flow_step (flow_id, logical_name, deleted);

-- C-1（若拍板顺带）：光罩库位
ALTER TABLE cim_reticle ADD COLUMN location_type VARCHAR(16) NULL;      -- STOCKER/OHB/NTB/TOOL
ALTER TABLE cim_reticle ADD COLUMN location_id  VARCHAR(64) NULL;       -- 逻辑引用库位/机台
ALTER TABLE cim_reticle ADD COLUMN shelf_no     VARCHAR(32) NULL;       -- 库位号

-- C-2（若拍板顺带）：Sorter Job 类型字典（Java 种子进 MdsDictSeedService）+ Wafer Map 模板
CREATE TABLE cim_wafer_map_tpl (...);  -- 模板头（map_code/name/mapping JSON/marker 规则）
```

注意：H2 改 UK 前先查原定义是 INDEX 还是 CONSTRAINT（V7 uk_cim_eqp_cap 的教训）；本列新增 UK 是新建 INDEX，无此风险。

---

## 5. 影响面清单（接线点）

| 层 | 文件 | 改动 |
|---|---|---|
| Flyway | V43__flow_structure.sql（h2/mysql） | 上表 |
| 实体/服务 | CimFlowStep、FlowAdminService（守门/View/克隆）、ContextResolver（logicalName 透出 + resolveAllExpanded）、CanvasXmlSupport、FlowController | A/B 件 |
| 权限 | 无新权限码（flow 域既有权限覆盖） | — |
| 消息 | FlowAdminService 新增守门键（撞名/展开环/深度超限/目标未发布）中英双语 | ~8 键 |
| 前端 | FlowPage（节点面板 + 步骤列）、FlowComparePage（开关 + path 对齐）、types/messages | A/B 件 |
| 测试 | FlowDomainTest 扩（logicalName 撞名/回退）+ 新 ExpandedResolveTest（两层嵌套/环/深度封顶/壳保留） | — |

---

## 6. 待拍板事项

| # | 问题 | 选项 | 推荐 |
|---|---|---|---|
| ① | logical_name 唯一性 | A. flow 内唯一（行业常态）  B. 全局唯一 | **A** |
| ② | SUBFLOW 展开 | A. 运行时展开 `?expand=subflow`（无落表）  B. 落库展开表/物化 | **A** |
| ③ | 顺带项 11/12 是否随 V43 | A. 一起做（Reticle 库位 + Sorter 字典 + Wafer Map 模板）  B. 只做 10，11/12 另开 V44 | **B**——V43 已经动 flow 骨架，收敛爆炸半径；11/12 无骨架风险，V44 很轻 |
| ④ | 画布 SUBFLOW 节点加「展开预览」入口 | A. 本轮加（只读列表）  B. 后置（对比页展开已够用） | **A**（改动很小，现场调试子流程时高频用） |

一句话结论：**A 件加一列一守门，B 件一个运行时展开器**——骨架改动集中在 CanvasNode/NodeEffective 两条 record 扩列与一个新解析方法，画布/导入/对比三处是机械接线，无破坏性结构变更。
