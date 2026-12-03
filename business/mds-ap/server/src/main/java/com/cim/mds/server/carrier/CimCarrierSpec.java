package com.cim.mds.server.carrier;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * 载具规格（Carrier Spec）——载具<b>规格层</b>主数据（V45 域重写）。
 *
 * <p>两层架构（载具管理设计 v2 §0）：规格层归 MDS（本表），实例层归 MES
 * （{@code mes_carrier} 逐台状态/计数/绑定）。本表维护行业口径的规格属性与
 * 三大寿命阈值：清洗上限（寿命轴，达上限强制 HOLD 评估）、单清洗周期绑定
 * 次数上限、单清洗周期累计使用时长上限（双重触发取先到）——阈值可空 = 不按
 * 该项触发。阈值随 {@code mds.carrier.spec.changed} 独立主题单向下发 MES 投影。</p>
 *
 * <p>spec_code 参与 MES 载具号生成（{@code {prefix}{spec_code}-{流水}}），
 * 全局唯一、建后不可改（全库跨域引用口径）；编辑锁三列与全库主数据同款。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_carrier_spec", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_carrier_spec", columnNames = {"spec_code", "deleted"})
})
public class CimCarrierSpec extends EditLockDefData {

    /** 规格编码（全局唯一，例：C25-6IN；参与 MES 载具号生成）。 */
    @Column(name = "spec_code", length = 32, nullable = false)
    private String specCode;

    /** 规格名称（例：6 寸 25 片标准盒）。 */
    @Column(name = "spec_name", length = 128, nullable = false)
    private String specName;

    /** 载具类型（mds.carrier_type 字典：CASSETTE/FOUP/RETICLE_BOX/WAFER_BOX/OTHER）。 */
    @Column(name = "carrier_type", length = 32)
    private String carrierType;

    /** 适用晶圆尺寸（英寸数字串，mds.wafer_size 字典："6"/"8"/"12"；可空 = 未限定）。 */
    @Column(name = "wafer_size", length = 16)
    private String waferSize;

    /** 额定槽数（E87 口径：FOUP=25 / 6 寸花篮=13 / 8 寸花篮=25；MES 绑定校验容量上限）。 */
    @Column(name = "capacity")
    private Integer capacity;

    /** 清洗上限——累计清洗次数寿命轴（可空=不限制；达上限 MES 清洗后置 HOLD 评估）。 */
    @Column(name = "clean_limit")
    private Integer cleanLimit;

    /** 单清洗周期绑定次数上限（清洗后复位；可空=不按次数触发）。 */
    @Column(name = "use_count_limit")
    private Integer useCountLimit;

    /** 单清洗周期累计使用时长上限，分钟（绑定/解绑差值累加；可空=不按时长触发）。 */
    @Column(name = "usage_time_limit_minutes")
    private Integer usageTimeLimitMinutes;

    /** 是否启用（停用后 MES 投影标记不可选，存量实例不受影响）。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
