# MES-AP 后端设计文档

> MES（制造执行系统）是业务层的一个 ap，与 `iam-ap`、`mds-ap` 同构。
> 与 MDS 的集成裁决见 [mds-mes-integration-design](mds-mes-integration-design.md)
> （分库 + 发布订阅 + 执行态投影；P1 FLOW 域已落地）。

## 0. 定位

- **归属**：`docs/business/mes-ap/`，业务 ap，基于平台框架（`docs/platform/server`）实现。
- **身份与准入**：经 **IAM（`iam-ap`）** 统一登录，不直接对接 LDAP / AD。

## 1. 认证与准入对接（已确认方案）

访问 `mes-ap` 时的校验链路：

1. **本地验签**：用 IAM 的 JWKS 公钥验证令牌签名与有效期（不每请求回查 IAM）。
2. **准入校验（IAM 管）**：检查令牌 `apps` claim 是否含 `mes-ap`；不含则拒绝进入。
3. **内部权限（业务自管）**：准入通过后，`mes-ap` 用自己的 **RBAC**（复用平台 §21.1）控制菜单 / 按钮 / 数据行级权限。

> 关键点：IAM 的刀在「准入（步骤 2）」结束，**步骤 3 完全由 mes-ap 自行控制**。

## 2. 内部权限（业务自管）

- 菜单 / 按钮 / 数据权限由 `mes-ap` 的 RBAC 承载，不依赖 IAM。
- 员工在某 ap 内的**业务角色**由该 ap 自己分配（IAM 只管粗角色组与准入）。

## 3. 已落地：MDS 执行态投影（P1）

- `projection` 包：`MesMdProjection`（投影表实体）+ `MdProjectionService`（`@MqListener` 消费）
  + `ProjectionController`（本库派工查询 `GET /api/v1/mes/projections`）。
- 迁移：`db/migration/{h2,mysql}/V1__mes_projection.sql`（宿主段 V1–V999）。
- 幂等键 `(domain, entity_id)`；版本单调门；载荷不含建模态 XML。
- 详见 [mds-mes-integration-design](mds-mes-integration-design.md) §6.1。

## 4. 待补章节（后续填充）

| 章节 | 内容 |
| --- | --- |
| §1 WIP 执行域 | 派工 / 追踪 / 报工模型（消费 MDS 投影，不复制建模表） |
| §2 内部 RBAC | 菜单 / 按钮 / 数据权限（平台 §21.1） |
| §3 ACK 与对账 | P2：`mds_md_delivery` 回执 + 版本对账（md-distribution §9） |
| §4 扩域 | P3：RECIPE / EQUIPMENT / REF_DATA 投影 |
| §5 生产部署 | Kafka/Pulsar + Redis 幂等（application.yml.example） |
