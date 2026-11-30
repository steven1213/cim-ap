package com.cim.mds.server.consumable;

import com.cim.mds.server.meta.DictDef;
import com.cim.mds.server.meta.DictDef.ItemDef;
import com.cim.mds.server.meta.MdsDomainModule;
import com.cim.mds.server.meta.MdsRoles;
import com.cim.mds.server.meta.MenuDef;
import com.cim.mds.server.meta.PermDef;
import com.cim.mds.server.meta.TextDef;
import com.cim.mds.server.security.MdsPermissions;
import com.cim.system.menu.MenuType;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * 质量与耗材域模块（V33/V34/V38/V44）——本域全部接线（权限种子/角色授权/菜单/
 * 译文/业务文案/编辑锁/字典）的<b>单一事实源</b>。耗材台账 + 消耗品 BOM + 物料别名
 * 三块；检验标准已独立为 InspectionModule。
 */
@Component
public class ConsumableModule implements MdsDomainModule {

    @Override
    public String key() {
        return "consumable";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.CONS_VIEW, "耗材查看"),
                new PermDef(MdsPermissions.CONS_CREATE, "耗材新建"),
                new PermDef(MdsPermissions.CONS_UPDATE, "耗材编辑"),
                new PermDef(MdsPermissions.CONS_DELETE, "耗材删除"),
                new PermDef(MdsPermissions.CONS_BOM_VIEW, "消耗品 BOM 查看"),
                new PermDef(MdsPermissions.CONS_BOM_CREATE, "消耗品 BOM 新建"),
                new PermDef(MdsPermissions.CONS_BOM_UPDATE, "消耗品 BOM 编辑/明细维护/激活/停用"),
                new PermDef(MdsPermissions.CONS_BOM_DELETE, "消耗品 BOM 删除"),
                new PermDef(MdsPermissions.MALIAS_VIEW, "物料别名查看"),
                new PermDef(MdsPermissions.MALIAS_CREATE, "物料别名新建"),
                new PermDef(MdsPermissions.MALIAS_UPDATE, "物料别名编辑"),
                new PermDef(MdsPermissions.MALIAS_DELETE, "物料别名删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(
                        MdsPermissions.CONS_VIEW, MdsPermissions.CONS_CREATE, MdsPermissions.CONS_UPDATE,
                        MdsPermissions.CONS_BOM_VIEW, MdsPermissions.CONS_BOM_CREATE, MdsPermissions.CONS_BOM_UPDATE,
                        MdsPermissions.CONS_BOM_DELETE,
                        MdsPermissions.MALIAS_VIEW, MdsPermissions.MALIAS_CREATE, MdsPermissions.MALIAS_UPDATE,
                        MdsPermissions.MALIAS_DELETE),
                MdsRoles.VIEWER, List.of(
                        MdsPermissions.CONS_VIEW, MdsPermissions.CONS_BOM_VIEW, MdsPermissions.MALIAS_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // —— 质量与耗材分组（检验标准迁出后本域独占，随模块走）——
        m.add(new MenuDef("grp.quality", null, MenuType.DIR, null, null, "mds.nav.group.quality", null, null, 36));
        m.add(new MenuDef("consumables", "grp.quality", MenuType.MENU, "/consumables", "ConsumablePage",
                "mds.nav.consumables", "box", MdsPermissions.CONS_VIEW, 20));
        m.add(new MenuDef("btn.consumable.create", "consumables", MenuType.BUTTON, null, null,
                "mds.nav.consumables.action.create", null, MdsPermissions.CONS_CREATE, 10));
        m.add(new MenuDef("btn.consumable.update", "consumables", MenuType.BUTTON, null, null,
                "mds.nav.consumables.action.update", null, MdsPermissions.CONS_UPDATE, 20));
        m.add(new MenuDef("btn.consumable.delete", "consumables", MenuType.BUTTON, null, null,
                "mds.nav.consumables.action.delete", null, MdsPermissions.CONS_DELETE, 30));
        m.add(new MenuDef("consBoms", "grp.quality", MenuType.MENU, "/cons-boms", "ConsBomPage",
                "mds.nav.consBoms", "layers", MdsPermissions.CONS_BOM_VIEW, 30));
        m.add(new MenuDef("btn.consBom.create", "consBoms", MenuType.BUTTON, null, null,
                "mds.nav.consBoms.action.create", null, MdsPermissions.CONS_BOM_CREATE, 10));
        m.add(new MenuDef("btn.consBom.update", "consBoms", MenuType.BUTTON, null, null,
                "mds.nav.consBoms.action.update", null, MdsPermissions.CONS_BOM_UPDATE, 20));
        m.add(new MenuDef("btn.consBom.delete", "consBoms", MenuType.BUTTON, null, null,
                "mds.nav.consBoms.action.delete", null, MdsPermissions.CONS_BOM_DELETE, 30));
        m.add(new MenuDef("materialAliases", "grp.quality", MenuType.MENU, "/material-aliases", "MaterialAliasPage",
                "mds.nav.materialAliases", "key-round", MdsPermissions.MALIAS_VIEW, 40));
        m.add(new MenuDef("btn.materialAlias.create", "materialAliases", MenuType.BUTTON, null, null,
                "mds.nav.materialAliases.action.create", null, MdsPermissions.MALIAS_CREATE, 10));
        m.add(new MenuDef("btn.materialAlias.update", "materialAliases", MenuType.BUTTON, null, null,
                "mds.nav.materialAliases.action.update", null, MdsPermissions.MALIAS_UPDATE, 20));
        m.add(new MenuDef("btn.materialAlias.delete", "materialAliases", MenuType.BUTTON, null, null,
                "mds.nav.materialAliases.action.delete", null, MdsPermissions.MALIAS_DELETE, 30));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.group.quality", "质量与耗材", "Quality & consumables"),
                new TextDef("mds.nav.consumables", "耗材台账", "Consumables"),
                new TextDef("mds.nav.consumables.action.create", "耗材·新建", "Consumable · create"),
                new TextDef("mds.nav.consumables.action.update", "耗材·编辑", "Consumable · update"),
                new TextDef("mds.nav.consumables.action.delete", "耗材·删除", "Consumable · delete"),
                new TextDef("mds.nav.consBoms", "消耗品 BOM", "Consumable BOMs"),
                new TextDef("mds.nav.consBoms.action.create", "BOM·新建", "BOM · create"),
                new TextDef("mds.nav.consBoms.action.update", "BOM·编辑", "BOM · update"),
                new TextDef("mds.nav.consBoms.action.delete", "BOM·删除", "BOM · delete"),
                new TextDef("mds.nav.materialAliases", "物料别名", "Material aliases"),
                new TextDef("mds.nav.materialAliases.action.create", "别名·新建", "Alias · create"),
                new TextDef("mds.nav.materialAliases.action.update", "别名·编辑", "Alias · update"),
                new TextDef("mds.nav.materialAliases.action.delete", "别名·删除", "Alias · delete"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.ofEntries(
                Map.entry("mds.biz.consumable.codeDuplicate", "耗材编码 {0} 已存在"),
                Map.entry("mds.biz.consumable.notFound", "耗材不存在: {0}"),
                Map.entry("mds.biz.consumable.equipmentNotFound", "存放设备不存在: {0}"),
                Map.entry("mds.biz.consumable.dictInvalid", "{0} 取值不在数据字典内: {1}"),
                Map.entry("mds.biz.consumable.warnPercentRange", "warnPercent 必须在 (0, 100] 内: {0}"),
                Map.entry("mds.biz.consumable.lifecycleInvalid", "生命周期取值非法: {0}（ACTIVE/END_OF_SALE/OBSOLETE）"),
                Map.entry("mds.biz.consumable.kindInvalid", "物料边界取值非法: {0}（CONSUMABLE/CHEMICAL/GAS/TARGET/DURABLE）"),
                Map.entry("mds.biz.alias.duplicate", "别名编码 {0} 在该耗材同类型下已存在"),
                Map.entry("mds.biz.alias.notFound", "物料别名不存在: {0}"),
                Map.entry("mds.biz.alias.typeInvalid", "别名类型 {0} 无效（ERP/VENDOR/INTERNAL）"),
                Map.entry("mds.biz.alias.consumableNotFound", "耗材不存在: {0}"),
                Map.entry("mds.biz.consBom.notFound", "消耗品 BOM 不存在: {0}"),
                Map.entry("mds.biz.consBom.codeDuplicate", "BOM 编码 {0} 已存在"),
                Map.entry("mds.biz.consBom.refMissing", "绑定上下文引用不存在或已删除: {0}"),
                Map.entry("mds.biz.consBom.statusEditNotAllowed", "状态 {0} 不允许编辑（仅 DRAFT 可改；生效版本请复制新 BOM）"),
                Map.entry("mds.biz.consBom.activateNotAllowed", "状态 {0} 不允许激活（仅 DRAFT 可激活）"),
                Map.entry("mds.biz.consBom.activateNoLines", "激活失败：BOM 明细行为空，至少一行消耗规则"),
                Map.entry("mds.biz.consBom.disableNotAllowed", "状态 {0} 不允许停用（仅 ACTIVE 可停用）"),
                Map.entry("mds.biz.consBom.deleteNotAllowed", "状态 {0} 不允许删除（SUPERSEDED 留追溯，ACTIVE 请先停用）"),
                Map.entry("mds.biz.consBom.specNotFound", "消耗品规格不存在: {0}"),
                Map.entry("mds.biz.consBom.specInvalid", "消耗品规格 {0} 不可引用（须 ACTIVE 且 CONSUMABLE，当前: {1}）"),
                Map.entry("mds.biz.consBom.specDuplicate", "同 BOM 下消耗品规格重复: {0}"),
                Map.entry("mds.biz.consBom.stdQtyInvalid", "标准用量必须为正数: {0}"),
                Map.entry("mds.biz.consBom.toleranceInvalid", "容差 % 必须在 [0, 100] 内: {0}"),
                Map.entry("mds.biz.consBom.paramRequired", "变量消耗行必须指定参数键: {0}"),
                Map.entry("mds.biz.consBom.paramInvalid", "参数键未注册或未启用: {0}"),
                Map.entry("mds.biz.consBom.paramQtyInvalid", "变量消耗行每参数单位用量必须为正数: {0}"),
                Map.entry("mds.biz.consBom.fixedNoParam", "固定用量行不允许指定参数键: {0}"),
                Map.entry("mds.biz.consBom.dictInvalid", "{0} 取值不在数据字典内: {1}"));
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.ofEntries(
                Map.entry("mds.biz.consumable.codeDuplicate", "Consumable code {0} already exists"),
                Map.entry("mds.biz.consumable.notFound", "Consumable not found: {0}"),
                Map.entry("mds.biz.consumable.equipmentNotFound", "Home equipment does not exist: {0}"),
                Map.entry("mds.biz.consumable.dictInvalid", "{0} is not in dictionary: {1}"),
                Map.entry("mds.biz.consumable.warnPercentRange", "warnPercent must be in (0, 100]: {0}"),
                Map.entry("mds.biz.consumable.lifecycleInvalid", "Invalid lifecycle: {0} (ACTIVE/END_OF_SALE/OBSOLETE)"),
                Map.entry("mds.biz.consumable.kindInvalid", "Invalid materialKind: {0} (CONSUMABLE/CHEMICAL/GAS/TARGET/DURABLE)"),
                Map.entry("mds.biz.alias.duplicate", "Alias code {0} already exists for this consumable under the same type"),
                Map.entry("mds.biz.alias.notFound", "Material alias not found: {0}"),
                Map.entry("mds.biz.alias.typeInvalid", "Alias type {0} is invalid (ERP/VENDOR/INTERNAL)"),
                Map.entry("mds.biz.alias.consumableNotFound", "Consumable not found: {0}"),
                Map.entry("mds.biz.consBom.notFound", "Consumable BOM not found: {0}"),
                Map.entry("mds.biz.consBom.codeDuplicate", "BOM code {0} already exists"),
                Map.entry("mds.biz.consBom.refMissing", "Binding context reference missing or deleted: {0}"),
                Map.entry("mds.biz.consBom.statusEditNotAllowed", "Status {0} does not allow editing (DRAFT only; copy a new BOM for released versions)"),
                Map.entry("mds.biz.consBom.activateNotAllowed", "Status {0} does not allow activation (DRAFT only)"),
                Map.entry("mds.biz.consBom.activateNoLines", "Activation failed: BOM has no consumption lines, at least one required"),
                Map.entry("mds.biz.consBom.disableNotAllowed", "Status {0} does not allow disabling (ACTIVE only)"),
                Map.entry("mds.biz.consBom.deleteNotAllowed", "Status {0} does not allow deletion (SUPERSEDED kept for traceability, disable ACTIVE first)"),
                Map.entry("mds.biz.consBom.specNotFound", "Consumable spec not found: {0}"),
                Map.entry("mds.biz.consBom.specInvalid", "Consumable spec {0} not referenceable (must be ACTIVE and CONSUMABLE, current: {1})"),
                Map.entry("mds.biz.consBom.specDuplicate", "Duplicate consumable spec in BOM: {0}"),
                Map.entry("mds.biz.consBom.stdQtyInvalid", "Standard qty must be positive: {0}"),
                Map.entry("mds.biz.consBom.toleranceInvalid", "Tolerance % must be in [0, 100]: {0}"),
                Map.entry("mds.biz.consBom.paramRequired", "Variable consumption line requires a param key: {0}"),
                Map.entry("mds.biz.consBom.paramInvalid", "Param key not registered or not enabled: {0}"),
                Map.entry("mds.biz.consBom.paramQtyInvalid", "Qty per param unit must be positive: {0}"),
                Map.entry("mds.biz.consBom.fixedNoParam", "Fixed-qty line must not carry a param key: {0}"),
                Map.entry("mds.biz.consBom.dictInvalid", "{0} is not in dictionary: {1}"));
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                // 耗材类别（V34/V37：TOOL 移除——耐用工具归 equipment 域）
                new DictDef("mds.consumable_type", "耗材类别", List.of(
                        new ItemDef("CHEMICAL", "化学品", 10),
                        new ItemDef("SLURRY", "研磨液", 20),
                        new ItemDef("GAS", "特气", 30),
                        new ItemDef("PART", "备件耗材", 40),
                        new ItemDef("TARGET", "靶材", 50),
                        new ItemDef("PACKAGING", "封装材料", 60),
                        new ItemDef("OTHER", "其他", 90))),
                // 计量单位（V34，耗材）
                new DictDef("mds.measure_unit", "计量单位", List.of(
                        new ItemDef("EA", "个（EA）", 10),
                        new ItemDef("BOX", "盒（BOX）", 20),
                        new ItemDef("SET", "套（SET）", 30),
                        new ItemDef("PACK", "包（PACK）", 40),
                        new ItemDef("BOTTLE", "瓶（BOTTLE）", 50),
                        new ItemDef("CAN", "罐（CAN）", 60),
                        new ItemDef("ROLL", "卷（ROLL）", 70))),
                // 耗材寿命管理方式（V34）：到期判定与预警触发归运行域
                new DictDef("mds.consumable_life_type", "寿命管理方式", List.of(
                        new ItemDef("CYCLE", "按使用次数", 10),
                        new ItemDef("DAYS", "按天数", 20),
                        new ItemDef("QTY", "按产量", 30),
                        new ItemDef("NONE", "无寿命管理", 90))),
                // BOM 消耗类型（V38）：FIXED 固定用量 / VARIABLE 变量消耗（参数×单位用量，公式计算归运行时）
                new DictDef("mds.cons_consume_type", "消耗类型", List.of(
                        new ItemDef("FIXED", "固定用量", 10),
                        new ItemDef("VARIABLE", "变量消耗", 20))),
                // BOM 用量基准（V38）：标准用量配合基准解释
                new DictDef("mds.cons_basis", "用量基准", List.of(
                        new ItemDef("PER_WAFER", "每片（Per Wafer）", 10),
                        new ItemDef("PER_LOT", "每批次（Per Lot）", 20),
                        new ItemDef("PER_RUN", "每次运行（Per Run）", 30))),
                // BOM 失效策略标记（V38）：MDS 只存策略标记，FEFO/FIFO 拣配执行归运行时
                new DictDef("mds.cons_expiry_policy", "失效策略", List.of(
                        new ItemDef("FEFO", "先到期先出（FEFO）", 10),
                        new ItemDef("FIFO", "先进先出（FIFO）", 20))));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.ofEntries(
                Map.entry("consumable", "cim_consumable"),
                Map.entry("consBom", "cim_cons_bom"),
                Map.entry("materialAlias", "cim_material_alias"));
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.ofEntries(
                Map.entry("consumable", MdsPermissions.CONS_UPDATE),
                Map.entry("consBom", MdsPermissions.CONS_BOM_UPDATE),
                Map.entry("materialAlias", MdsPermissions.MALIAS_UPDATE));
    }
}
