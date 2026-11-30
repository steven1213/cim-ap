package com.cim.mds.server.wafemap;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * Wafer Map 模板（V44 收官轮，评审 D1②）——E142/E85 口径裁剪的最小集。
 *
 * <p>主数据只管「模板怎么画格子」：die 网格（行×列）+ 可选 die 尺寸（μm）+
 * 边缘方向（NOTCH/FLAT）+ die 原点四角。映射数据本体（gooddie 位图、测试
 * 数据归档、map 上下载格式）归运行域——MES 执行时按模板网格 + 原点解析
 * 载具内 die 坐标。template_code 全局唯一、建后不可改；编辑锁三列与全库
 * 主数据同款。</p>
 *
 * <p>6 寸厂够用为度：CP/FT 交界按 wafer_size 选模板，一行一列网格是退化
 * 合法形态（整片单 die，如 GT 测试片）。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_wafer_map_template", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_wafer_map_template", columnNames = {"template_code", "deleted"})
})
public class CimWaferMapTemplate extends EditLockDefData {

    /** 边缘方向：豁口（8/12 寸主流）。 */
    public static final String NOTCH = "NOTCH";
    /** 边缘方向：平边（6 寸主流）。 */
    public static final String FLAT = "FLAT";

    /** die 原点四角：网格 (1,1) 落在晶圆的哪个角（map 解析起点）。 */
    public static final String ORIGIN_UPPER_LEFT = "UPPER_LEFT";
    public static final String ORIGIN_UPPER_RIGHT = "UPPER_RIGHT";
    public static final String ORIGIN_LOWER_LEFT = "LOWER_LEFT";
    public static final String ORIGIN_LOWER_RIGHT = "LOWER_RIGHT";

    /** 模板编码（全局唯一，建后不可改；例：WM-6IN-STD）。 */
    @Column(name = "template_code", length = 64, nullable = false)
    private String templateCode;

    /** 模板名称（例：6 寸标准 die 网格）。 */
    @Column(name = "template_name", length = 128, nullable = false)
    private String templateName;

    /** 适用晶圆尺寸（英寸数字串，mds.wafer_size 字典："6"/"8"/"12"；可空 = 通用）。 */
    @Column(name = "wafer_size", length = 16)
    private String waferSize;

    /** die 网格行数（≥1；1 = 整片单 die 退化形态）。 */
    @Column(name = "grid_rows", nullable = false)
    private Integer gridRows;

    /** die 网格列数（≥1）。 */
    @Column(name = "grid_cols", nullable = false)
    private Integer gridCols;

    /** die 宽度（μm，可空——仅网格口径够用时留空）。 */
    @Column(name = "die_width_um")
    private Integer dieWidthUm;

    /** die 高度（μm，可空）。 */
    @Column(name = "die_height_um")
    private Integer dieHeightUm;

    /** 边缘方向（NOTCH 豁口 / FLAT 平边；可空）。 */
    @Column(name = "notch_or_flat", length = 16)
    private String notchOrFlat;

    /** die 原点四角（UPPER_LEFT/UPPER_RIGHT/LOWER_LEFT/LOWER_RIGHT；可空）。 */
    @Column(name = "die_origin", length = 16)
    private String dieOrigin;

    /** 是否启用。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
