# MDS 主数据域全量对标评审——支撑 MES WIP 全流程闭环（2026-11-28）

> 评审方法：三轮审核。① 行业七域对标（ISA-95 / SEMI E 系列 / 主流商用 MES）；
> ② WIP 闭环 13 场景 × 主数据支撑清单逐项核对；③ 系统边界审核（MDS 定义层 vs MES 执行层 vs RMS）。
> 行业参考：Critical Manufacturing《Advanced MES Capabilities for Semiconductor》、
> Siemens Opcenter Semi（Camstar）、Applied SmartFactory/FAB300、INFICON FPS、益普 SiFactory、芯享 Nebula，
> 标准 SEMI E10/E40/E87/E90/E94/E116/E157、ISA-95(IEC 62264) Part 2/4/8。
> 结论先行：**MDS「定义层」八域骨架已达标，缺的是「规则策略域」的 8 个规则对象与载具/资格两个域的横向扩展；
> WIP 执行实体（Lot/Wafer/事务史）按边界划归 MES-ap，MDS 只欠它 8 类「可配置规则 + 字典」的弹药。**

---

## 0. 现状盘点（V39 止）

| 域组 | 已建内容（迁移号） |
|---|---|
| 位置拓扑 | Site/Fab/Area/Bay/Stage 五层、AreaGroup、EditLock（V1–V3） |
| 产品工艺 | Technology(V5)、Product(V6/V25/V26/V35)、Flow 全家(V12–V16/V22–V24)、Operation(V20)、StepParam/ParamDef、Reticle(V32)、ProductFlow/Override/Compare/Import |
| EDC 数采 | 参数定义/参数集/报告模板(SVID 显式)/设备映射/方案（V28） |
| 设备资源 | EquipmentClass/Equipment/Unit(V7/V8/V35)、ToolGroup、Capability(V7/V21/V35)、StockerBank(V9)、运输设备 |
| 载具 | Carrier(E87, V31/V35) |
| 质量 | InspectionStd 头+项(V33)、Consumable 规格+寿命三轨(V34/V37)、ConsBom(V38) |
| 班组 | ShiftDefs/Schedule/Swaps/Logs(V17/V19) |
| 系统 | Dict、StateModel(V10)、NamingRule(V11)、ReasonCode 树(V16)、ControlSwitch(V18)、ICM 约束模型(V22)、动态查询三层(V39) |

流程细则已建模：step_type（PROCESS/INSPECT/REWORK/DECISION/SPLIT/MERGE/START/END）、
qtime_min/max（步级）、cim_flow_qtime（跨站级，超时 HOLD/SCRAP）、rework_limit、
batch_mode（SERIAL/PARALLEL/BATCH）+ batch_size、hold_point/hold_reason、sampling_rate、
ICM（BEFORE_TRACK_IN/BEFORE_DISPATCH/…，effect ALLOW/HOLD/SCRAP，内置模板 QTIME_OVER_HOLD/BIN_ROUTE）、
发布守门（START/END 可达、REWORK 回边上游、SPLIT/MERGE 度数、无环）。

---

## 1. 第一轮审核：行业七域对标矩阵

依据：ISA-95 四类资源（物料/设备/人员/物理资产）Class-Definition-Instance-Lot 分层；
「定义层—实例层—上下文层—规则层—事件层」五层划分（对标 Critical Manufacturing 建模指南）。

| 行业域 | MDS 对应 | 覆盖判定 | 差距要点 |
|---|---|---|---|
| D1 产品与物料 | technology/product/consumable/consBom | **基本覆盖** | 缺：①物料三套料号别名（原厂/内部/客户）②Wafer Map 模板（E142/E85 最小集）③投料数量口径字段（wafer↔die 主数量切换口径，CP→FT 交界的 Die 计数）④化学品/气体/靶材主数据（可由 consumable 扩 material_kind，现有 CONSUMABLE/DURABLE 二分不够） |
| D2 工艺路线 | operations/flow 全家 | **领先**（细分项最全） | 缺：①Step Logical Name（同一定义多处复用不同业务名，减少主数据条数的行业核心手法）②可复用子流程块（layer 级 sub-flow 复用+上下文解析；现 FlowImport 是导入不是引用复用）③Runcard/电子流转卡模板 |
| D3 设备资源 | class/equipment/unit/toolGroup/capability/stateModel | **基本覆盖** | 缺：①**设备资格矩阵**（Equipment×Recipe×Product×生效期，Qual 过期锁机规则；现 capability 是 {capabilityCode, waferSize} 条目，无时间维、无 recipe 维）②PM 计划/触发条件主数据 ③设备 Dedication（专机规则，toolGroup 有一部分）④Chamber Matching 组（多腔校准组）⑤Load Port 建模 |
| D4 载具 | carrier(E87)/reticle | **部分覆盖** | 缺：①Slot Map/污染等级/清洁计数归零（6 寸 cassette 场景可裁剪但字段应预留）②Reticle 库位管理（INFICON durable 库位+状态模型；reticle 现有属性够基础，缺 shelf/stocker 位置语义） |
| D5 人员组织 | org/users(IAM)/shift 全套 | **基本覆盖** | 缺：①岗位资格矩阵（人×工站×工序×设备，资质到期提醒）②审批链定义（可复用 approval ap，但 MDS 需提供「审批场景→角色」映射主数据） |
| D6 质量规格 | inspectionStd/EDC/reasonCode 树 | **基本覆盖** | 缺：①Bin Code 字典独立化（BIN_ROUTE 模板引用的 bin 码表目前散在流程里）②判定字典（合格/让步接收/返工/报废，ICM effect 是子集）③OCAP/NCL 模板（属 QMS 执行层，MDS 只需模板编码主数据） |
| D7 规则策略 | flow_rule/ICM/qtime/hold_point/naming/stateModel | **最大缺口区** | 缺 8 个规则对象，见第 2 轮 GAP-01~08 |
| A1 集成主数据 | EDC 设备映射（CEID→模板） | **基本覆盖** | 缺：报警码映射（ALID→reason_code 关联）、LoadPort/Carrier 对象清单（E87 对象表）——6 寸半自动场景可后置 |
| A2 系统参数 | dict/naming/reasonCode 树(无限层)/stateModel | **覆盖** | reason_code 已是 parent_id+level_no 无限层树，满足 E10 三层原因码+要求 |

---

## 2. 第二轮审核：WIP 闭环 13 场景支撑核对

判定口径：**MDS 交付「规则对象+字典」，MES 交付「执行事务」。场景列出的每项规则若 MDS 无对象承载，即记缺口。**

| # | 闭环场景 | MDS 已支撑 | 缺口（GAP 编号） |
|---|---|---|---|
| 1 | 开批 Lot Formation | naming_rule（编码规则）；productFlow 唯一 ACTIVE（版本必选防错）；naming 保留作废号语义可配 | **GAP-01** Lot Priority 等级字典（Hot/急单/量产/试样/返工）+提升权限规则；**GAP-02** 母批/Pilot(Send-ahead) 配对规则；投料数量口径（归 D1） |
| 2 | Move/TrackIn/TrackOut | ICM 四个检查点 + effect 三态 + flow 步序；四项防呆可由 flow+ICM+capability 解析 | 无硬缺口（track-in 前校验所需对象齐：flow 版本、capability、recipe_ref、E10 状态在 MES/EAP 侧） |
| 3 | 拆合批 Split/Merge | step.batch_mode/batch_size；SPLIT/MERGE 结构节点+守门 | **GAP-03** 合批对齐规则对象（同 product×同 flow×同 node 对齐口径、数量守恒由 MES 执行但校验口径是 MDS 规则）；**GAP-04** Sorter Job 类型字典（分离/合并/转移/组合/分类(随机化/压缩/倒置/指定分布)/翻转——Critical Manufacturing 八类）；尾批(Tailend)建档规则 |
| 4 | Hold/Release | hold_point/hold_reason；reason_code 树；ICM 自动 HOLD | **GAP-05** Hold 类型字典（Man/Auto/Future/工程/质量/客诉/借出）+作用范围四级（Lot/Wafer/Carrier/Equipment）+放行条件矩阵（谁放/是否 MRB/是否 OCAP 关闭） |
| 5 | 返工 Rework | REWORK step_type、rework_limit、回边守门 | **GAP-06** 返工 Spec 覆盖规则（返工片沿用/覆盖原 Spec 口径）；返工 WIP 记账口径（E10：Rework 计 Productive——文档级约定） |
| 6 | 报废 Scrap | ICM SCRAP；reason_code 树 | Loss Code 分级可直接复用 reason_code 树（建议建 hold/scrap/loss 三个 type_key 子树——字典种子级工作，非结构缺口） |
| 7 | Genealogy 追溯 | flow 版本化（FROZEN/ACTIVE 快照）+flow_event_hist+全表 8 审计列：能回答「当时用的哪一版」 | 无结构缺口（Wafer 级轨迹在 MES/E90；MDS 侧 versioned 定义已够） |
| 8 | Q-time | cim_flow_qtime（跨站+动作）+ ICM QTIME_OVER_HOLD | **GAP-07** Q-time 预警阈值（提前 N 分钟）与分设备组限值变体（现仅 flow 级 from/to） |
| 9 | 抽检 Sampling | inspectionStd（AQL/抽样/缺陷等级）+step.sampling_rate | **GAP-08** Sampling Plan 对象化（层级 Lot/Wafer/片、频率每N批/按设备/按时间、抽片规则固定/随机/首末片、动态加严降频开关），绑定 inspectionStd 与 EDC 参数 |
| 10 | 派工优先级 | tool_group_member.priority；capability 条目化 | **GAP-01**（同上）+ 资格矩阵（D3①）+ 全局/区域两层派工规则库（P2，派工引擎归 MES/RTD，MDS 供规则对象） |
| 11 | E10 状态 | state_model（可自定义六态）；E116 映射规则可在状态模型内配 | Assist Event 阈值、E116→E10 映射模板（P3，归 EAP 侧主数据） |
| 12 | 实验管理 | — | **GAP-09** Experiment Definition（POR 偏离：改 flow/step/recipe/跳步+实验片拆合点+数据回收）（P2，量产后需求） |
| 13 | 变更 ECN | flow 版本+approval ap 审批流 | 变更影响面评估（在途批次清单）属 MES 执行查询，MDS 无需新对象 |

---

## 3. 第三轮审核：边界裁定（明确不做，防止 MDS 膨胀）

| 候选缺口 | 裁定 | 理由 |
|---|---|---|
| Lot/Wafer/事务史（E90 片级轨迹、move 事务、WIP 记账） | **不建**——MES-ap | MDS 是定义层；V27 删 wip_reason_event 示例表即是此裁定 |
| SPC 控制限/实时 OOC | **不建**（既有口径） | 明确排除实时采集；EDC 规格限已够 |
| Recipe 本体管理 | **不建**——RMS | MDS 只持 recipe_ref 指派口径（已落地 V29/V30） |
| 派工/排程引擎 | **不建**——MES/RTD | MDS 供优先级字典、资格矩阵、切换代价等规则对象 |
| MRB/OCAP/8D 执行流 | **不建**——QMS/MES | MDS 只供判定字典与模板编码 |
| E87 LoadPort 状态机/E90/E40/E94 运行时对象 | **不建**——EAP/MES | 6 寸半自动 AMHS 场景优先级低 |
| 设备网络安全（E187）合规字段 | **不建** | 6 寸老旧设备场景不适用 |

---

## 4. 缺口清单汇总（按优先级）

| 编号 | 缺口 | 优先级 | 理由 |
|---|---|---|---|
| GAP-01 | Lot Priority 等级字典+提升权限规则 | **P1** | 派工闭环的地基；实现极轻（字典+规则两行接线） |
| GAP-05 | Hold 类型字典+作用范围+放行条件矩阵 | **P1** | 任何 WIP 闭环都离不开 Hold/Release；reason_code 树可直接挂载 |
| GAP-03 | 合批对齐规则+尾批规则对象 | **P1** | MES 拆合批的判定口径源；不先定，执行层会硬编码 |
| GAP-02 | 母批/Pilot 配对规则 | P2 | 6 寸厂 Pilot 用量低 |
| GAP-04 | Sorter Job 类型字典 | P2 | 6 寸手动机台为主，Sorter 自动化后置 |
| GAP-08 | Sampling Plan 对象化 | **P1** | inspectionStd 已有抽样字典但无「计划」对象（层级/频率/抽片规则） |
| D3① | 设备资格矩阵（×Recipe×Product×生效期） | **P1** | 派工准入前置；Qual 过期锁机规则 |
| GAP-07 | Q-time 预警阈值+设备组变体 | P2 | flow 级已可跑，预警是增强 |
| GAP-06 | 返工 Spec 覆盖规则 | P2 | 一条规则对象 |
| D1①②③ | 物料别名/Wafer Map 模板/数量口径 | P2 | 口径字段轻量，Map 模板后置 |
| D2①② | Step Logical Name/子流程块复用 | P2 | 行业核心手法；影响 flow 模型结构，需单独设计轮 |
| GAP-09 | 实验管理 | P3 | 量产阶段需求 |
| D5① | 岗位资格矩阵 | P2 | 依赖 IAM 人员域扩展 |

---

## 5. 改进路线图（V40+，每项含建模内容与接线清单）

### V40 WIP 规则包一（P1 三件套，一个迁移）
1. **Lot Priority（GAP-01）**：`cim_lot_priority`（priority_code/grade/默认分值/自动升级规则 escalate_after_hours/escalate_to）+ 提升权限码；接线七处+EDIT_PERM 不涉及（无编辑锁可免）。
2. **Hold 管理（GAP-05）**：`cim_hold_type`（type_key: MAN/AUTO/FUTURE/ENG/QUAL/CUST/LOAN；scope: LOT/WAFER/CARRIER/EQUIP；release_requires: 放行角色集+是否 MRB+是否需 OCAP 关闭）；reason_code 下建 hold 子树种子。
3. **合批对齐规则（GAP-03）**：`cim_batch_rule`（product 维：对齐口径 SAME_NODE/SAME_STEP_TYPE、数量守恒开关、尾批阈值 tailend_min_qty）。

### V41 资格与抽检（P1 两件）
4. **设备资格矩阵**：`cim_equipment_qual`（equipment_id × recipe_ref? × product_id? × from/to 生效期 × qual_state QUALIFIED/EXPIRED/SUSPENDED；过期动作 LOCK）；与 capability 关系：capability=静态能跑，qual=时效性许可，两表并存各司其职。
5. **Sampling Plan（GAP-08）**：`cim_sampling_plan`（plan_code、level LOT/WAFER/WAFER_SET、frequency EVERY_N_LOTS/BY_EQUIP/BY_INTERVAL、pick_rule FIXED/RANDOM/FIRST_LAST/BY_SLOT、绑定 inspection_std_id + edc 参数集；动态加严开关 tighten_on_fail）。

### V42 横向扩展（P2 批）
6. 物料域：consumable.material_kind 扩 CHEMICAL/GAS/TARGET；product 增 qty_unit_mode(WAFER/DIE) 口径字段；物料别名表（三套料号）。
7. Q-time 增强：预警提前量 warn_before_min + 设备组维度变体（tool_group_id 可空外键）。
8. 返工 Spec 覆盖规则（flow 级 rework_spec_mode: INHERIT/OVERRIDE）。
9. 母批/Pilot 配对规则（product 级 pilot_qty/pilot_interval）。

### V43 结构增强（P2，单独设计轮）
10. Step Logical Name + 子流程块复用（flow_step 增加 logical_name；flow 引用 sub_flow_id+layer 上下文解析）——影响画布/导入/对比三处，需独立评审。
11. Reticle 库位（reticle + location/shelf 字段+状态）。
12. Sorter Job 类型字典、Wafer Map 模板最小集。

### 待拍板事项
- ①V40 三件套是否按上述口径开工？②设备资格矩阵与 capability 的并存口径是否认可？③Step Logical Name/子流程块复用（V43，动 flow 骨架）是否纳入本期？

> **拍板与落地记录（2026-11-28 → 11-30）**：三项均已拍板并落地——①按口径开工（V40）；②并存口径认可（V41）；③纳入且单独设计轮完成（docs/business/mds-ap/server/v43-subflow-design.md，四项拍板后实施）。

---

## 5.1 落地台账（收官，2026-11-30）

| 轮次 | 内容 | 提交 | 验证 |
|---|---|---|---|
| V40 | 优先级/Hold 类型/合批对齐（P1 三件套）+ 编辑锁权限映射补齐 + 保存错误统一 toast | 84d5f41 | 域测试全绿 |
| V41 | 设备资格矩阵（运行时过期判定 GET /equipment-quals/check，SUSPENDED>EXPIRED>QUALIFIED × LOCK>WARN）+ 抽检计划 | 84d5f41 | QualSamplingDomainTest |
| V42 | material_kind 扩 CHEMICAL/GAS/TARGET + 别名表 + 数量口径/Pilot + 返工 Spec 覆盖 + Q-time 预警/设备组变体 | ecb2afd | V42DomainTest |
| V43 | Step Logical Name（flow 内唯一/空回退）+ SUBFLOW 运行时展开（layer/parentStepCode/path，深度封顶 5，DFS 防环）+ 画布/对比展开 | 5c86dbf | FlowV43Test，144 绿 |
| V44 | Reticle 库位 shelf/slot + Wafer Map 模板最小集（wafemap 域，E142/E85 裁剪）+ Sorter Job 八类字典（备案不建表） | 6ea6646 | WaferMapDomainTest，146 绿 + tsc 绿 |

演示种子：`WipRuleDemoSeed` 六域 23 条幂等（5 优先级/7 Hold/2 合批/4 资格/3 抽检/2 Wafer Map 模板）。

---

## 6. 一句话结论（收官更新）

原判定的缺口已全部补齐：**8 个规则对象 + 2 类字典 + Wafer Map 模板 + 流程结构增强（Logical Name/SUBFLOW）均已在 V40–V44 落地**。MDS 主数据层对「MES WIP 全量闭环」的支撑就位；剩余 P3 项（实验管理 GAP-09、岗位资格矩阵 D5①依赖 IAM 人员域）留量产阶段评估。运行态（批级 Hold/跳批/动态抽样/批次上下文）按边界声明归 MES 执行域，MDS 不建模。
