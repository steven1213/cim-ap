# MES 设备执行域设计（P1：最小闭环）

> 状态：评审稿 v1（2026-12-03）
> 前置：`route-execution-design.md`（路线执行引擎，V8 已落地）。本设计收口其 §4.2 明确留白的 TrackIn 设备校验链。
> 铁律：无兼容层；跨 AP 一律集成事件禁 HTTP 直调；改平台字段必双方言建列；Flyway 编号不重号。

---

## §0 架构定位与裁决

### 0.1 两层分工（与载具/产品/Flow 同构）

| 层 | 归属 | 内容 |
|---|---|---|
| 设备主数据 | MDS | Equipment/EquipmentUnit/Capability/StateModel（E30 迁移规则）、字典守门、编辑锁 |
| 设备执行账 | MES | **状态真相源**（stateCode 随执行事务自动演进）、状态履历（append-only）、互斥占用账、TrackIn 校验收口 |

### 0.2 关键裁决：状态真相源归 MES

设备状态是**执行属性**而非主数据属性：TrackIn/Out 自动切换（SBY↔PRD）发生在 MES 执行事务内，若真相源留 MDS 则投影单向（MES 不回写）必然漂移。裁决：

1. **MES 持执行态真相**：投影初始态来自 MDS，此后随 MES 事务演进；
2. **人工改状态在 MDS 管理侧**（E30 迁移守门 + 事件下发覆盖 MES 投影）——主数据级人工修正优先级高于执行态自动账（EAP/人工修正场景）；
3. **MES 不设人工改状态端点**（P1 口径；6 寸厂设备状态人工操作统一走 MDS 设备管理页）；
4. MES 自动切换**不走迁移规则表**——行业固定口径 SBY→PRD→SBY，无需投影 statemodel。

### 0.3 范围外（P2 清单见 §6）

腔体（EquipmentUnit）级状态机、Qual 资格校验、E10 报表/OEE、EAP 自动状态源、Assist 事件阈值、派工、PM 计划。

---

## §1 行业对标结论

### 1.1 SEMI E10 六基本状态（互斥、覆盖全部时间）

| 状态 | 中文 | 计入 Uptime | 判定要点 |
|---|---|---|---|
| PRD | 生产 | 是 | 正在加工产品晶圆 |
| SBY | 待机 | 是 | 具备加工能力但无活可干 |
| ENG | 工程 | 是 | Qual 跑片、Recipe 调试、实验 |
| SDT | 计划停机 | 否 | PM 保养、预定改机、定期校准 |
| UDT | 非计划停机 | 否 | 故障、异常停机、等备件 |
| NST | 非排程时间 | 否 | 停线放假、封存、无订单 |

可树形扩展子状态（`PRD/ACQ/CAM-A` 路径式，OPC UA 40100 口径）。P1 直接使用 MDS 字典 `mds.equip_state` 现有项（不另造枚举），投影透传 stateCode。

### 1.2 状态模型三要素

状态集 + 迁移规则 + 事件源（EAP 自动 or 人工），每次切换带**原因码**（非计划停机强制），每时间段归属唯一状态。MDS statemodel 域已建模（CimStateModel/CimStateTransition），设备 update 已接 `validateTransition(MODEL_EQUIPMENT, from, to)` E30 守门。

### 1.3 TrackIn 资格硬门（Execution Eligibility）

行业为实时硬门而非报表：设备状态须 **SBY 才可上机**（EZ-MES 口径：开工自动 SBY→PRD，TrackOut 后回 SBY）、互斥占用（一台设备同时只能有一个在机 Lot）。

### 1.4 履历

每次状态切换 append（from/to/reason/source/user/occurred_at），审计与 OEE 数据基础；照执行引擎 `mes_lot_step_hist` 同款只追加纪律。

---

## §2 领域建模

### 2.1 MDS 侧（V10：无新表，仅服务与发布）

**`EquipmentAdminService.changeState(id, req)` 新事务端点**：

```
POST /api/v1/mds/equipments/{id}/state
req: { stateCode, reasonCode?, remark? }
```

- 守门链：设备存在 → 字典 `mds.equip_state` 校验 → `stateModelService.validateTransition(MODEL_EQUIPMENT, old, new)` → **UDT/SDT 必填 reasonCode**（原因字典 `mds.equip_reason`，若无该字典则 remark 必填，实现时按现有字典目录裁决）→ 同态直接幂等返回
- 权限：新增 `mds:equipment:state`（设备改状态，独立于 EQUIPMENT_UPDATE——状态切换是高频车间操作，不应要求全量编辑权）
- 写回 stateCode 同事务发布事件（§2.3）

**`EquipmentEventPublisher` 新建**（照 `CarrierSpecEventPublisher` 范式）：

- TOPIC = `mds.equipment.changed`，TYPE = `EQUIPMENT_CHANGED`
- Payload（record）：

```java
record EquipmentPayload(
    String eventId, String equipmentCode, String equipmentName,
    String classCode, String waferSizes,        // CSV 透传
    Integer batchMin, Integer batchMax,
    String stateCode,                           // 当前状态
    String version,                             // mds_version（单调门）
    String state,                               // ACTIVE / DISABLED
    String tenantId)
```

- 发布点：create / update / **changeState** / delete（DISABLED）同事务 outbox；ObjectProvider no-op 兜底、序列化失败 fail-fast

### 2.2 MES 侧（V9 两表，双方言）

**`mes_equipment` 投影表**（含执行态）：

| 列 | 类型 | 说明 |
|---|---|---|
| id / tenant_id / created_at / updated_at / deleted / create_user | 公共 | 同载具投影 |
| equipment_code | VARCHAR(64) UK(deleted) | 业务键 |
| equipment_name | VARCHAR(128) | |
| class_code | VARCHAR(32) | 设备分类 |
| wafer_sizes | VARCHAR(64) | CSV 可载晶径 |
| batch_min / batch_max | INT NULL | 批容量 |
| **state_code** | VARCHAR(16) NOT NULL | **执行态真相源**（初始=MDS 下发值） |
| mds_version | BIGINT | 单调门 |
| synced_at | TIMESTAMP | |

**`mes_equipment_state_hist` 履历表**（append-only）：

| 列 | 类型 | 说明 |
|---|---|---|
| id / tenant_id / created_at / deleted / create_user | 公共 | |
| equipment_code | VARCHAR(64) NOT NULL | |
| from_state / to_state | VARCHAR(16) NOT NULL | |
| reason_code | VARCHAR(64) NULL | |
| remark | VARCHAR(255) NULL | |
| **source** | VARCHAR(16) NOT NULL | `PROJECTION`（MDS 下发）/ `TRACK_IN` / `TRACK_OUT` / `INIT` |
| occurred_at | TIMESTAMP NOT NULL | |

实体/仓储新增：`MesEquipment` / `MesEquipmentRepository`（findByEquipmentCodeAndDeletedFalse、findForUpdateByEquipmentCode PESSIMISTIC_WRITE）、`MesEquipmentStateHist` / `MesEquipmentStateHistRepository`。

### 2.3 投影消费（照 Flow 图投影范式）

`MesEquipmentProjectionService` @MqListener(`mds.equipment.changed`, group=mes-projection)：

- 幂等：框架 eventId + 业务键 `(EQUIPMENT, equipmentCode)` 唯一 + `mds_version` 单调门（乱序旧版本丢弃）
- apply：upsert 字段；**state_code 覆盖写**（裁决 0.2-2：MDS 人工修正优先）+ 履历 source=PROJECTION
- DISABLED：仅标记，不删行（旧账可追溯）

查询接口：`GET /api/v1/mes/execution/equipments`（列表，含当前 state）、`GET /api/v1/mes/execution/equipments/{code}/hist`。

---

## §3 事务集与状态联动

### 3.1 TrackIn 校验链收口（route-execution §4.2 留白补全）

`MesExecutionService.trackIn` 现有校验后**追加**（写锁序：Lot → Equipment，无反向环）：

```
① 设备存在：mes_equipment 按 equipment_code 查（写锁 findForUpdate）
② enabled（未 DISABLED）
③ state_code = SBY（行业硬门：非 SBY 2004，报当前状态）
④ 互斥占用：查无其他 Lot（≠本 lot）track_in_eqp_id=该设备 且 step_state=TRACKED_IN
   —— 无需新占用表：mes_lot 已有 TrackIn 三要素缓存，写锁下查询即可
⑤ 通过 → 随同事务：equipment.state_code=PRD + 履历(TRACK_IN) + lot.track_in_eqp_id
```

### 3.2 TrackOut / 事务内状态联动

- **TrackOut**：随事务 `PRD→SBY`（履历 source=TRACK_OUT）；设备为 SBY 时幂等不重复记履历
- **HOLD / MOVE_OUT / complete**：不动设备状态（上机期间 HOLD 仍占机，符合物理现实）
- 履历与状态写均随执行事务提交——异常整体回滚（照 BindResult 裁决精神：副作用同事务）

### 3.3 消息表（mes.biz.execution.* 追加）

| 键 | 场景 |
|---|---|
| mes.biz.execution.eqpNotFound | 设备 {0} 不存在（投影未同步） |
| mes.biz.execution.eqpDisabled | 设备 {0} 已停用 |
| mes.biz.execution.eqpNotStandby | 设备 {0} 当前状态 {1}，仅 SBY 可上机 |
| mes.biz.execution.eqpOccupied | 设备 {0} 已被批次 {1} 占用 |

### 3.4 权限

- MES：设备投影/履历查询复用 `mes:execution:view`（执行域内）
- MDS：新增 `mds:equipment:state` + 菜单 BUTTON

---

## §4 前端

### 4.1 MES 设备执行页（ExecutionPage 内新增 Tab 或独立 EquipmentPage）

- 设备列表（投影）：编码/名称/class/晶径/批容量/当前状态徽标（E10 六色）
- 设备详情抽屉：状态履历时间线（from→to/reason/source/时间）
- TrackIn 表单 eqpId 改为**设备下拉**（取投影列表，SBY 项可选，非 SBY 置灰+原因提示）——替代自由文本

### 4.2 MDS 设备管理页

- 行操作加「改状态」：状态下拉 + 原因码 + 备注；UDT/SDT 时原因必填校验
- EquipmentPage 顶部状态徽标同步事件后自动刷新

---

## §5 种子 / 测试 / 验收

### 5.1 种子

- MDS：EquipmentStateDemoSeed 不需要（演示设备已有，补 2-3 台覆盖 SBY/UDT 状态即可，进现有设备种子或独立 DemoSeed id=equipment-state-demo）
- MES：EquipmentProjectionDemoSeed（dependsOn 无）兜底 3 台投影（SBY×2、UDT×1），并演示执行域闭环的设备占用

### 5.2 测试用例（MesEquipmentExecutionTest + MDS EquipmentStateTest）

1. 投影幂等：同版本重放不重复、乱序旧版本丢弃、DISABLED 标记不删行
2. TrackIn 设备守门：不存在 2004 / DISABLED / 非 SBY（报当前态）/ 已被占用（互斥）
3. TrackIn 通过：设备 PRD + 履历 TRACK_IN 随同事务（异常回滚验证）
4. TrackOut：PRD→SBY 幂等（重复 TrackOut 场景不重复记履历）
5. MDS changeState：E30 迁移非法 409、UDT 缺原因 400、同态幂等
6. 履历顺序：INIT → TRACK_IN → TRACK_OUT → PROJECTION 修正，source 正确
7. 投影覆盖：MDS 改状态后 MES state 覆盖 + 履历 PROJECTION

### 5.3 端到端验收（IAM 令牌全链）

MDS 建设备 → activate 事件 → MES 投影可见（SBY）→ Lot 四段事务 TrackIn 绑该设备（PRD）→ TrackOut（SBY）→ MDS 改 UDT + 原因 → MES 投影覆盖 + 履历 4 条 source 齐全 → TrackIn 被拒（eqpNotStandby）。

---

## §6 P2 清单（本次不做）

| 项 | 说明 |
|---|---|
| 腔体级状态机 | EquipmentUnit 投影 + TrackIn 腔体校验（双级状态联动） |
| Qual 资格校验 | MDS Capability/EquipmentCapability 投影，TrackIn 校验设备-步骤能力匹配 |
| E10 报表 / OEE | 基于履历聚合 Uptime/Availability/MTBF/MTTR |
| EAP 自动状态源 | SECS/GEM 事件驱动状态（当前仅人工+事务自动） |
| Assist 事件阈值 | 短时人工介入不切状态的时长阈值 |
| 未来 Hold / 派工联动 | 设备视角的排程约束 |
