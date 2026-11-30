package com.cim.mds.server.wiprule;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * 抽检计划（Sampling Plan）——检验/量测的触发与抽片口径源（V41，GAP-08）。
 *
 * <p>level LOT/WAFER/WAFER_SET；频率三类 EVERY_N_LOTS（每 N 批）/ BY_EQUIP
 * （按机台各计频）/ BY_INTERVAL（间隔分钟）；抽片规则 FIXED/RANDOM/FIRST_LAST/
 * BY_SLOT + pick_value（随机比例%/首尾片数/槽位号）。绑定 inspection_std_id
 * （V33 检验标准）与 edc_param_set_id（V28 EDC 参数集）均可空。执行计数与触发
 * 归 MES，MDS 只存口径。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_sampling_plan", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_sampling_plan", columnNames = {"plan_code", "deleted"})
})
public class CimSamplingPlan extends EditLockDefData {

    /** 抽检层级：按批。 */
    public static final String LEVEL_LOT = "LOT";
    /** 抽检层级：按片。 */
    public static final String LEVEL_WAFER = "WAFER";
    /** 抽检层级：按片组。 */
    public static final String LEVEL_WAFER_SET = "WAFER_SET";

    /** 频率：每 N 批。 */
    public static final String FREQ_EVERY_N_LOTS = "EVERY_N_LOTS";
    /** 频率：按机台各计频。 */
    public static final String FREQ_BY_EQUIP = "BY_EQUIP";
    /** 频率：按时间间隔（分钟）。 */
    public static final String FREQ_BY_INTERVAL = "BY_INTERVAL";

    /** 抽片规则：固定槽位/固定片数。 */
    public static final String PICK_FIXED = "FIXED";
    /** 抽片规则：随机（pick_value=比例 %）。 */
    public static final String PICK_RANDOM = "RANDOM";
    /** 抽片规则：首尾片（pick_value=各取片数）。 */
    public static final String PICK_FIRST_LAST = "FIRST_LAST";
    /** 抽片规则：按槽位号（pick_value=槽位号，逗号分隔语义由 MES 解析）。 */
    public static final String PICK_BY_SLOT = "BY_SLOT";

    /** 计划编码（全局唯一，建后不可改）。 */
    @Column(name = "plan_code", length = 32, nullable = false)
    private String planCode;

    /** 计划名称。 */
    @Column(name = "plan_name", length = 128, nullable = false)
    private String planName;

    /** 抽检层级（LOT/WAFER/WAFER_SET）。 */
    @Column(name = "level", length = 16, nullable = false)
    private String level = LEVEL_LOT;

    /** 频率类型（EVERY_N_LOTS/BY_EQUIP/BY_INTERVAL）。 */
    @Column(name = "frequency_type", length = 16, nullable = false)
    private String frequencyType = FREQ_EVERY_N_LOTS;

    /** 频率值（N 批数 / 分钟数；BY_EQUIP 可空=每机每批）。 */
    @Column(name = "frequency_value")
    private Integer frequencyValue;

    /** 抽片规则（FIXED/RANDOM/FIRST_LAST/BY_SLOT）。 */
    @Column(name = "pick_rule", length = 16, nullable = false)
    private String pickRule = PICK_FIXED;

    /** 抽片参数（随机比例 % / 首尾各取片数 / 槽位号）。 */
    @Column(name = "pick_value")
    private Integer pickValue;

    /** 绑定检验标准（cim_inspection_std 主键；可空）。 */
    @Column(name = "inspection_std_id", length = 64)
    private String inspectionStdId;

    /** 绑定 EDC 参数集（cim_edc_param_set 主键；可空）。 */
    @Column(name = "edc_param_set_id", length = 64)
    private String edcParamSetId;

    /** 失败动态加严（下一次频率减半的口径开关；执行归 MES）。 */
    @Column(name = "tighten_on_fail", nullable = false)
    private Boolean tightenOnFail = Boolean.FALSE;

    /** 是否启用。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
