# MES 载具生命周期管理设计（Carrier Management）

> 状态：**待用户确认（v2，2026-12-03 架构修正）**｜裁决来源：用户裁决「规格属主数据，归 MDS；MDS 现有逐台台账不对就重写」+ 行业对标 + 拍板项
> 关联文档：`mds-mes-integration-design.md`（集成事件模式）、`product-order-work-order-design.md`（Lot 域）

## §0 架构定位（v2 修正，替代 v2 前拍板项 A/F）

**规格=主数据 → MDS；实例=执行 → MES**（与产品/工艺路线同构）：

| 层 | 归属 | 内容 |
|---|---|---|
| 规格层（Type） | **MDS** | 载具规格主数据：类型/尺寸/槽数/清洗上限/使用次数上限/时长上限——阈值规则在此维护 |
| 实例层（Unit） | **MES** | 逐台载具：编号/状态/清洗次数/使用计数/绑定批次——生命周期台账唯一权威 |

- **MDS 载具域重写（不做兼容）**：现有 `cim_carrier` 是逐台台账（无规格层、与 MES 实例职责冲突）→ **整域重写为规格主数据**，旧表废弃。
- **集成单向**：MDS → MES 规格下发（集成事件投影，同产品/工艺模式）；MES **不再**向 MDS 回写实例事件（MDS 已无逐台表），AMHS 内容物视图留 P2。
- 行业依据不变：两层分工、MES 权威、一物一码、用过必脏、清洗上限=强制停用评估、履历只追加。

## §1 背景与范围

Auto3 升级：MES 批量创建载具（规格从 MDS 获取），维护状态/清洗次数/清洗上限/使用次数/使用时长。

**P0**：MDS 规格重写 + 发布、MES 投影、批量创建、状态机、绑定/解绑、清洗闭环、阈值触发、履历。
**P2**：RFID 自动采集、设备端口拒绝接收脏载具（E90）、SlotMap 片级槽位、AMHS 内容物视图、Q-time 联动。

## §2 行业对标结论（裁决依据）

1. 规格层/实例层分离，阈值挂规格、计数记实例（C280 按时长、C400 按次数 5000 次的判例形态）。
2. MES 是载具生命周期唯一权威：MCS 只搬不判、EAP 只做瞬时采集。
3. 一物一码：MES 生成的实例号即全局唯一码，全生命周期不变。
4. 用过必脏：解绑即 DIRTY；清洗复位使用计数，清洗次数累计不复位（寿命轴）。
5. 清洗上限语义：达上限强制停用（HOLD）做报废评估，人工处置。
6. 履历只追加不可涂改（对齐 mes-order-domain-rule）。

## §3 建模设计

### 3.1 MDS：cim_carrier_spec 载具规格主数据（重写，V45）

| 列 | 类型 | 说明 |
|---|---|---|
| spec_code | varchar(32) UK(deleted) | 规格码，如 `C25-6IN`（参与 MES 载具号生成） |
| spec_name | varchar(128) | 名称，如「6 寸 25 片标准盒」 |
| carrier_type | varchar(32) | 类型，字典 `mds.carrier_type`（CASSETTE/FOSB/FOUP/...），与设备 `carrier_types` 同词表 |
| wafer_size | varchar(16) | 适用尺寸，字典 `mds.wafer_size`（"6"/"8"/"12"，V35 口径） |
| capacity | int | 额定槽数（E87：FOUP=25 / 花篮=13/25） |
| clean_limit | int | 清洗上限（寿命轴；可空=不限制） |
| use_count_limit | int | 单清洗周期绑定次数上限（可空=不按次数触发） |
| usage_time_limit_minutes | int | 单清洗周期累计使用时长上限（可空=不按时长触发） |
| enabled/deleted/version/审计列 | | BaseDefData 体系，雪花 id |

- **迁移 V45（双方言）**：`DROP TABLE cim_carrier`（旧逐台台账废弃，dev 库本就重启清数据）+ `CREATE TABLE cim_carrier_spec`。
- **代码重写清单**：`CimCarrier→CimCarrierSpec`、Repository/AdminService/Controller 重写为规格 CRUD；`CarrierModule` 权限码改 `mds:carrier-spec:view|create|update|delete`（Module 自声明+超管短路，无授权迁移负担）；菜单「载具规格」仍挂 `grp.equipment` 组（component `CarrierSpecPage`）；译文/业务文案同步重写；`domains/carrier` 前端域与 `CarrierPage.tsx` 重写为规格维护页。
- 设备域不受影响：`carrier_types`/`carrier_category` 是字符串口径，与规格表无 FK。

### 3.2 MDS→MES 规格发布（独立主题）

- MDS 新建 `CarrierSpecEventPublisher`（照 `MdReleasePublisher` 模式：ObjectProvider no-op、业务事务内 outbox 发布）。
- **独立主题 `mds.carrier.spec.changed`**（不复用 `mds.md.released`——阈值字段是载具专属，不污染通用主数据契约）。载荷：`{eventId, specCode, specName, carrierType, waferSize, capacity, cleanLimit, useCountLimit, usageTimeLimitMinutes, version, state, tenantId}`。
- 触发点：规格创建/更新/停用/删除后同事务发布；state=DISABLED 时 MES 投影标记不可选（存量实例不受影响）。

### 3.3 MES：mes_carrier_spec 规格投影（V7）

| 列 | 说明 |
|---|---|
| spec_code UK / spec_name / carrier_type / wafer_size / capacity | 规格快照（展示与绑定校验用） |
| clean_limit / use_count_limit / usage_time_limit_minutes | 阈值实时值（MDS 调整后随事件更新，立即生效） |
| state / version | ACTIVE 才可批量创建选型；幂等键 `(CARRIER_SPEC, spec_code)` |
| tenant_id / 审计列 | MesMdProjection 同构 |

消费器 `MesCarrierSpecProjectionService`（`@MqListener`，eventId 幂等框架包裹；MQ 未装配 no-op）。

### 3.4 MES：mes_carrier 实例（计数层）

| 列 | 类型 | 说明 |
|---|---|---|
| carrier_no | varchar(64) UK(deleted) | 实例号=全局唯一码 `{prefix}{spec_code}-{5位流水}` |
| spec_code | varchar(32) | 引用投影（校验与展示实时读投影，规格调整立即生效，无快照列） |
| status | varchar(32) | 状态机见 §4 |
| clean_count | int | 累计清洗次数（寿命轴） |
| use_count | int | 本清洗周期绑定次数（清洗后复位） |
| usage_minutes | int | 本清洗周期累计使用时长（绑定/解绑差值累加） |
| current_lot_no | varchar(64) | 当前绑定批次（IN_USE 非空；与 mes_lot.carrier_id 互指） |
| hold_reason / scrapped_reason | varchar(255) | 停用/报废原因 |
| last_cleaned_at / first_use_at | datetime | 清洗与投用时间 |

### 3.5 MES：mes_carrier_event 履历（只追加）

carrier_no / event_type（CREATE/BIND/UNBIND/CLEAN_START/CLEAN_DONE/HOLD/RELEASE/SCRAP/THRESHOLD_ALERT）/ lot_no / before_status / after_status / detail(JSON) / 审计列。单点 Recorder，不更新不删除。

## §4 状态机与阈值触发

```
AVAILABLE --bind--> IN_USE --unbind--> DIRTY --clean_start--> IN_CLEANING --clean_done--> AVAILABLE
    旁路：HOLD（达清洗上限/人工停用）--release(人工,需权限)--> AVAILABLE
          任意态 --scrap--> SCRAPPED（终态）
```

**阈值触发（绑定入口守门，无需定时器——计数只在绑定/解绑变化）**：

| 触发 | 时机 | 动作 |
|---|---|---|
| use_count ≥ use_count_limit 或 usage_minutes ≥ usage_time_limit（双重触发取先到） | bind 时读投影阈值检查 | 拒绝绑定，实例置 DIRTY + 告警 |
| clean_count ≥ clean_limit | clean_done 时检查 | 本次清洗后置 HOLD（非 AVAILABLE）+ 告警 |

> **落地裁决（开发期）**：绑定被拒以**结果承载**（`BindResult.rejectedReason`，HTTP 200）而非抛
> BizException——置 DIRTY、THRESHOLD_ALERT 履历与告警必须随**同一事务**落库，抛异常会把它们
> 一起回滚（置脏失效）。前端按 rejectedReason 弹拒绝提示并刷新列表。

告警经平台通知域（cim-notify-starter 已接入 mes-ap），接收角色=管理员；阈值检查在写锁事务内。

## §5 批量创建（MES）

- 入参：`specCode + quantity + prefix(默认 CAR-)`；规格必须存在于投影且 state=ACTIVE。
- 编号：`{prefix}{spec_code}-{5位流水}`，流水取该前缀+规格现有最大值+1 顺序生成；`UK(carrier_no, deleted)` 兜底。
- 初始 AVAILABLE、计数 0；单次上限 500 台；同事务写 CREATE 履历。

## §6 集成与绑定口径

**MDS→MES 单向（规格下发，§3.2/§3.3）**。MES 绑定/解绑为 MES 域内动作，不发跨 AP 事件。

**MES↔Lot（拍板项 C）**：
- 绑定入口在**载具页**（选批次+确认），Lot 页只读显示载具号。
- 绑定校验（载具写锁 `findForUpdateByCarrierNo`）：载具 AVAILABLE + 投影规格 ACTIVE + Lot 存在未作废 + Lot 数量 ≤ 投影 capacity；同事务更新 `mes_carrier.current_lot_no` 与 `mes_lot.carrier_id` 互指。
- 解绑：清双侧引用，载具 → DIRTY。

## §7 API 与页面

**MDS（重写）**：`GET|POST|PUT|DELETE /api/v1/mds/carrier-specs`；前端 `CarrierSpecPage` 重写（规格 CRUD：阈值字段+帮助文案+字典校验）。
**MES（新建）**：`GET /carriers`(分页/状态筛选)、`POST /carriers/batch`、`GET /carriers/{no}`、`POST /carriers/{no}/bind|unbind|clean|hold|release|scrap`、`GET /carriers/{no}/events`；前端两页：**载具台账页**（列表+阈值进度列+批量创建弹窗+行操作+履历抽屉）、**载具规格页**（投影只读视图：规格/阈值/版本/状态）。MES 菜单新组「载具管理」，权限码 `mes:carrier:view|manage`，i18n `mes.carrier.*` zh/en。

## §8 迁移与种子

| AP | 迁移 | 种子 |
|---|---|---|
| MDS | **V45__carrier_spec.sql**（双方言：drop cim_carrier + create cim_carrier_spec） | CatalogSeed 随 Module 重写（菜单/权限/译文）；演示规格 2 条进 DemoSeed |
| MES | **V7__mes_carrier.sql**（双方言：投影表+实例表+履历表+UK+索引） | 投影依赖 MDS 事件（dev 无 MQ 时由 DemoSeed 直接种 2 条投影数据兜底，标注「事件到达以 MDS 为准」）；实例 20 台覆盖各状态 |

## §9 验收口径

1. MDS 建规格 → MES 投影出现（MQ 开启时；dev 无 MQ 用种子兜底）→ 批量创建选型可见。
2. 批量创建 N 台 → 编号连续无重、CREATE 履历完整。
3. 绑定→解绑→清洗闭环：状态机流转、履历完整、计数复位/累计正确；MDS 调整阈值后 MES 绑定守门随之生效。
4. 阈值触发：伪造计数达上限 → 绑定被拒/清洗后 HOLD + 告警消息。
5. 并发：双事务同时绑定同一载具 → 一成功一拒绝（写锁验证）。
6. MDS 重写回归：carrier 相关 tsc/build/测试绿；设备域不受影响。
7. `mvn test` 契约测试绿；IAM 令牌端到端打全部新端点。
