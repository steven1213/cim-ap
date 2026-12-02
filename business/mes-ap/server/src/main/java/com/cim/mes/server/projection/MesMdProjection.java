package com.cim.mes.server.projection;

import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * MES 执行态投影行——MDS 主数据在 MES 的<b>最小视图</b>，不是 MDS 表的镜像。
 *
 * <p>只有派工热路径必需字段 + 版本锚点 + 幂等键；建模态（版本族、ECN、XML、历史版本）
 * 留在 MDS。这样 MDS 加字段不会波及 MES，除非派工真的需要（扩展性关键）。
 * 设计依据：docs/business/mes-ap/server/mds-mes-integration-design.md §0/§4。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_md_projection", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_md_projection_key", columnNames = {"domain", "entity_id", "deleted"})
})
public class MesMdProjection extends BaseDefData {

        /** MDS 最新发布批次号（溯源锚点；同一实体只保留一行当前态，批次更新时覆盖）。 */
    @Column(name = "release_id", length = 64, nullable = false)
    private String releaseId;

    /** MDS 实体主键（溯源锚点）。 */
    @Column(name = "entity_id", length = 64, nullable = false)
    private String entityId;

    /** 业务编码（flow_code 等），派工查询用。 */
    @Column(name = "entity_code", length = 64)
    private String entityCode;

    /** 域编码（FLOW / RECIPE / ...）。 */
    @Column(name = "domain", length = 32, nullable = false)
    private String domain;

    /** 站点范围；Site 是业务主数据（tenant 是部署隔离，二者不互替）。 */
    @Column(name = "site_code", length = 64)
    private String siteCode;

    /** 状态快照（ACTIVE / FROZEN / DISABLED）。 */
    @Column(name = "state", length = 32)
    private String state;

    /** 展示名。 */
    @Column(name = "name", length = 128)
    private String name;

    /** MDS 侧实体版本锚点——只接受单调不减的版本，防消息乱序回退。 */
    @Column(name = "mds_version", nullable = false)
    private Long mdsVersion;

    /** 大载荷外置引用（配方 body / 点表）；只存引用，不解析内容。 */
    @Column(name = "payload_ref", length = 256)
    private String payloadRef;

    /** 消费落表时间。 */
    @Column(name = "synced_at")
    private LocalDateTime syncedAt;
}
