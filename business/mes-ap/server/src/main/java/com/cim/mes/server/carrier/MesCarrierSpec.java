package com.cim.mes.server.carrier;

import java.time.LocalDateTime;

import com.cim.core.model.BaseDefData;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * 载具规格投影行——MDS 载具规格在 MES 的<b>最小视图</b>（V7，载具管理设计 v2 §3.3）。
 *
 * <p>规格层主数据归 MDS（cim_carrier_spec）；本表经独立主题
 * {@code mds.carrier.spec.changed} 单向投影。阈值三列是<b>实时值</b>不是快照——
 * MDS 调整后随事件更新，绑定守门立即生效。幂等键 {@code (CARRIER_SPEC, spec_code)}
 * + mds_version 单调门防乱序回退。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "mes_carrier_spec", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mes_carrier_spec", columnNames = {"spec_code", "deleted"})
})
public class MesCarrierSpec extends BaseDefData {

    /** 规格码（幂等键；参与实例号生成 {prefix}{spec_code}-{流水}）。 */
    @Column(name = "spec_code", length = 32, nullable = false)
    private String specCode;

    /** 规格名。 */
    @Column(name = "spec_name", length = 128)
    private String specName;

    /** 载具类型（CASSETTE/FOUP/...，展示用）。 */
    @Column(name = "carrier_type", length = 32)
    private String carrierType;

    /** 适用晶圆尺寸（英寸数字串）。 */
    @Column(name = "wafer_size", length = 16)
    private String waferSize;

    /** 额定槽数（绑定校验：Lot 数量 ≤ capacity）。 */
    @Column(name = "capacity")
    private Integer capacity;

    /** 清洗上限（寿命轴实时值；null = 不限制）。 */
    @Column(name = "clean_limit")
    private Integer cleanLimit;

    /** 单清洗周期绑定次数上限（实时值；null = 不按次数触发）。 */
    @Column(name = "use_count_limit")
    private Integer useCountLimit;

    /** 单清洗周期累计使用时长上限（分钟，实时值；null = 不按时长触发）。 */
    @Column(name = "usage_time_limit_minutes")
    private Integer usageTimeLimitMinutes;

    /** 状态（ACTIVE 可批量创建选型；DISABLED 标记不可选，存量实例不受影响）。 */
    @Column(name = "state", length = 32)
    private String state;

    /** MDS 侧实体版本锚点——只接受单调不减的版本，防消息乱序回退。 */
    @Column(name = "mds_version", nullable = false)
    private Long mdsVersion;

    /** 消费落表时间。 */
    @Column(name = "synced_at")
    private LocalDateTime syncedAt;
}
