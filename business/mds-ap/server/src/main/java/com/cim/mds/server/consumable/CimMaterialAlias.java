package com.cim.mds.server.consumable;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import com.cim.mds.server.editlock.EditLockDefData;

/**
 * 物料别名（Material Alias，V42 评审 P2）——耗材三套料号体系的映射桥。
 *
 * <p>行业口径：同一颗物料在 ERP / 厂商 / 内部三套编码体系里各有料号，MES 与
 * ERP/采购对接时按 {@code alias_type + alias_code} 反查 consumable。
 * alias_type：ERP（ERP 料号）/ VENDOR（厂商料号）/ INTERNAL（内部料号）。
 * 同一 consumable 同一 type 下可挂多个别名（V42 uk 按 consumable+type+code 三元唯一）。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cim_material_alias", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cim_material_alias",
                columnNames = {"consumable_id", "alias_type", "alias_code", "deleted"})
})
public class CimMaterialAlias extends EditLockDefData {

    /** 别名类型：ERP 料号。 */
    public static final String TYPE_ERP = "ERP";
    /** 别名类型：厂商料号。 */
    public static final String TYPE_VENDOR = "VENDOR";
    /** 别名类型：内部料号。 */
    public static final String TYPE_INTERNAL = "INTERNAL";

    /** 耗材（cim_consumable 主键）。 */
    @Column(name = "consumable_id", length = 64, nullable = false)
    private String consumableId;

    /** 别名类型（ERP/VENDOR/INTERNAL）。 */
    @Column(name = "alias_type", length = 16, nullable = false)
    private String aliasType;

    /** 别名编码（料号本体）。 */
    @Column(name = "alias_code", length = 64, nullable = false)
    private String aliasCode;
}
