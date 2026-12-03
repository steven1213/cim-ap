package com.cim.mds.server.equipment;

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
 * 设备管理域模块（v2/V44）——本域全部接线（权限种子/角色授权/菜单/译文/业务文案/
 * 编辑锁/字典）的<b>单一事实源</b>。Class—Instance—Capability（ISA-95 设备对象模型）
 * + 机台组（Work Center）+ 存储区 Bank（SEMI E88 zone）。
 */
@Component
public class EquipmentModule implements MdsDomainModule {

    @Override
    public String key() {
        return "equipment";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.EQC_VIEW, "机型模板查看"),
                new PermDef(MdsPermissions.EQC_CREATE, "机型模板新建"),
                new PermDef(MdsPermissions.EQC_UPDATE, "机型模板编辑"),
                new PermDef(MdsPermissions.EQC_DELETE, "机型模板删除"),
                new PermDef(MdsPermissions.TOOL_GROUP_VIEW, "机台组查看"),
                new PermDef(MdsPermissions.TOOL_GROUP_CREATE, "机台组新建"),
                new PermDef(MdsPermissions.TOOL_GROUP_UPDATE, "机台组编辑/成员维护"),
                new PermDef(MdsPermissions.TOOL_GROUP_DELETE, "机台组删除"),
                new PermDef(MdsPermissions.EQUIPMENT_VIEW, "设备查看"),
                new PermDef(MdsPermissions.EQUIPMENT_CREATE, "设备新建"),
                new PermDef(MdsPermissions.EQUIPMENT_UPDATE, "设备编辑"),
                new PermDef(MdsPermissions.EQUIPMENT_DELETE, "设备删除"),
                new PermDef(MdsPermissions.EQUIPMENT_STATE, "设备改状态"),
                new PermDef(MdsPermissions.CAPABILITY_VIEW, "设备能力查看"),
                new PermDef(MdsPermissions.CAPABILITY_CREATE, "设备能力新建"),
                new PermDef(MdsPermissions.CAPABILITY_UPDATE, "设备能力编辑"),
                new PermDef(MdsPermissions.CAPABILITY_DELETE, "设备能力删除"),
                new PermDef(MdsPermissions.BANK_VIEW, "存储区查看"),
                new PermDef(MdsPermissions.BANK_CREATE, "存储区新建"),
                new PermDef(MdsPermissions.BANK_UPDATE, "存储区编辑"),
                new PermDef(MdsPermissions.BANK_DELETE, "存储区删除"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(
                        MdsPermissions.EQC_VIEW, MdsPermissions.EQC_CREATE, MdsPermissions.EQC_UPDATE,
                        MdsPermissions.TOOL_GROUP_VIEW, MdsPermissions.TOOL_GROUP_CREATE, MdsPermissions.TOOL_GROUP_UPDATE,
                        MdsPermissions.EQUIPMENT_VIEW, MdsPermissions.EQUIPMENT_CREATE, MdsPermissions.EQUIPMENT_UPDATE,
                        MdsPermissions.EQUIPMENT_STATE,
                        MdsPermissions.CAPABILITY_VIEW, MdsPermissions.CAPABILITY_CREATE, MdsPermissions.CAPABILITY_UPDATE,
                        MdsPermissions.BANK_VIEW, MdsPermissions.BANK_CREATE, MdsPermissions.BANK_UPDATE),
                MdsRoles.VIEWER, List.of(
                        MdsPermissions.EQC_VIEW, MdsPermissions.TOOL_GROUP_VIEW,
                        MdsPermissions.EQUIPMENT_VIEW, MdsPermissions.CAPABILITY_VIEW,
                        MdsPermissions.BANK_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // 挂「设备管理」组（grp.equipment 为装配层静态分组；载具等其它模块菜单也挂此组）
        // 三页合一：机台台账 /equipments 覆盖加工与搬运设备（按机型大类筛选）；
        // 动线：机型模板先行 → 派生实例 → 机台组=派工候选池（Work Center）→ 能力 → 存储区
        m.add(new MenuDef("equipmentClasses", "grp.equipment", MenuType.MENU, "/equipment-classes", "EquipmentClassPage",
                "mds.nav.equipmentClasses", "sliders", MdsPermissions.EQC_VIEW, 10));
        m.add(new MenuDef("equipments", "grp.equipment", MenuType.MENU, "/equipments", "EquipmentPage",
                "mds.nav.equipments", "monitor", MdsPermissions.EQUIPMENT_VIEW, 20));
        // 搬运设备 = 机台台账的 AMHS 视图（kind=MATERIAL：OHT/OHS/Stocker/OHB/NTB），薄 wrapper 固化筛选
        m.add(new MenuDef("transportEquipments", "grp.equipment", MenuType.MENU, "/transport-equipments", "TransportEquipmentsPage",
                "mds.nav.transportEquipments", "monitor", MdsPermissions.EQUIPMENT_VIEW, 21));
        m.add(new MenuDef("toolGroups", "grp.equipment", MenuType.MENU, "/tool-groups", "ToolGroupPage",
                "mds.nav.toolGroups", "boxes", MdsPermissions.TOOL_GROUP_VIEW, 30));
        m.add(new MenuDef("capabilities", "grp.equipment", MenuType.MENU, "/capabilities", "CapabilityPage",
                "mds.nav.capabilities", "shield", MdsPermissions.CAPABILITY_VIEW, 40));
        m.add(new MenuDef("btn.equipment.create", "equipments", MenuType.BUTTON, null, null,
                "mds.nav.equipments.action.create", null, MdsPermissions.EQUIPMENT_CREATE, 10));
        m.add(new MenuDef("btn.equipment.update", "equipments", MenuType.BUTTON, null, null,
                "mds.nav.equipments.action.update", null, MdsPermissions.EQUIPMENT_UPDATE, 20));
        m.add(new MenuDef("btn.equipment.delete", "equipments", MenuType.BUTTON, null, null,
                "mds.nav.equipments.action.delete", null, MdsPermissions.EQUIPMENT_DELETE, 30));
        m.add(new MenuDef("btn.equipment.state", "equipments", MenuType.BUTTON, null, null,
                "mds.nav.equipments.action.state", null, MdsPermissions.EQUIPMENT_STATE, 40));
        m.add(new MenuDef("btn.equipmentClass.create", "equipmentClasses", MenuType.BUTTON, null, null,
                "mds.nav.equipmentClasses.action.create", null, MdsPermissions.EQC_CREATE, 10));
        m.add(new MenuDef("btn.equipmentClass.update", "equipmentClasses", MenuType.BUTTON, null, null,
                "mds.nav.equipmentClasses.action.update", null, MdsPermissions.EQC_UPDATE, 20));
        m.add(new MenuDef("btn.equipmentClass.delete", "equipmentClasses", MenuType.BUTTON, null, null,
                "mds.nav.equipmentClasses.action.delete", null, MdsPermissions.EQC_DELETE, 30));
        m.add(new MenuDef("btn.equipmentClass.derive", "equipmentClasses", MenuType.BUTTON, null, null,
                "mds.nav.equipmentClasses.action.derive", null, MdsPermissions.EQUIPMENT_CREATE, 40));
        m.add(new MenuDef("btn.toolGroup.create", "toolGroups", MenuType.BUTTON, null, null,
                "mds.nav.toolGroups.action.create", null, MdsPermissions.TOOL_GROUP_CREATE, 10));
        m.add(new MenuDef("btn.toolGroup.update", "toolGroups", MenuType.BUTTON, null, null,
                "mds.nav.toolGroups.action.update", null, MdsPermissions.TOOL_GROUP_UPDATE, 20));
        m.add(new MenuDef("btn.toolGroup.delete", "toolGroups", MenuType.BUTTON, null, null,
                "mds.nav.toolGroups.action.delete", null, MdsPermissions.TOOL_GROUP_DELETE, 30));
        m.add(new MenuDef("btn.capability.create", "capabilities", MenuType.BUTTON, null, null,
                "mds.nav.capabilities.action.create", null, MdsPermissions.CAPABILITY_CREATE, 10));
        m.add(new MenuDef("btn.capability.update", "capabilities", MenuType.BUTTON, null, null,
                "mds.nav.capabilities.action.update", null, MdsPermissions.CAPABILITY_UPDATE, 20));
        m.add(new MenuDef("btn.capability.delete", "capabilities", MenuType.BUTTON, null, null,
                "mds.nav.capabilities.action.delete", null, MdsPermissions.CAPABILITY_DELETE, 30));
        // —— 存储区 Bank（Stocker 内逻辑分区，SEMI E88 zone 口径；转运规则同页维护）——
        m.add(new MenuDef("banks", "grp.equipment", MenuType.MENU, "/banks", "BankPage",
                "mds.nav.banks", "inbox", MdsPermissions.BANK_VIEW, 50));
        m.add(new MenuDef("btn.bank.create", "banks", MenuType.BUTTON, null, null,
                "mds.nav.banks.action.create", null, MdsPermissions.BANK_CREATE, 10));
        m.add(new MenuDef("btn.bank.update", "banks", MenuType.BUTTON, null, null,
                "mds.nav.banks.action.update", null, MdsPermissions.BANK_UPDATE, 20));
        m.add(new MenuDef("btn.bank.delete", "banks", MenuType.BUTTON, null, null,
                "mds.nav.banks.action.delete", null, MdsPermissions.BANK_DELETE, 30));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.equipments", "机台台账", "Equipment"),
                new TextDef("mds.nav.transportEquipments", "搬运设备", "Transport equipment"),
                new TextDef("mds.nav.equipments.action.create", "机台·新建", "Equipment · create"),
                new TextDef("mds.nav.equipments.action.update", "机台·编辑", "Equipment · update"),
                new TextDef("mds.nav.equipments.action.delete", "机台·删除", "Equipment · delete"),
                new TextDef("mds.nav.equipmentClasses", "机型模板", "Equipment classes"),
                new TextDef("mds.nav.equipmentClasses.action.create", "机型·新建", "Equipment class · create"),
                new TextDef("mds.nav.equipmentClasses.action.update", "机型·编辑", "Equipment class · update"),
                new TextDef("mds.nav.equipmentClasses.action.delete", "机型·删除", "Equipment class · delete"),
                new TextDef("mds.nav.equipmentClasses.action.derive", "机型·派生机台", "Equipment class · derive equipment"),
                new TextDef("mds.nav.toolGroups", "机台组", "Tool groups"),
                new TextDef("mds.nav.toolGroups.action.create", "机台组·新建", "Tool group · create"),
                new TextDef("mds.nav.toolGroups.action.update", "机台组·编辑", "Tool group · update"),
                new TextDef("mds.nav.toolGroups.action.delete", "机台组·删除", "Tool group · delete"),
                new TextDef("mds.nav.capabilities", "设备能力", "Capabilities"),
                new TextDef("mds.nav.capabilities.action.create", "设备能力·新建", "Capability · create"),
                new TextDef("mds.nav.capabilities.action.update", "设备能力·编辑", "Capability · update"),
                new TextDef("mds.nav.capabilities.action.delete", "设备能力·删除", "Capability · delete"),
                new TextDef("mds.nav.banks", "存储区 Bank", "Stocker banks"),
                new TextDef("mds.nav.banks.action.create", "存储区·新建", "Stocker bank · create"),
                new TextDef("mds.nav.banks.action.update", "存储区·编辑", "Stocker bank · update"),
                new TextDef("mds.nav.banks.action.delete", "存储区·删除", "Stocker bank · delete"),
                new TextDef("mds.nav.equipments.action.state", "设备·改状态", "Equipment · change state"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.of(
                "mds.biz.equipment.referencedNoDelete",
                "机台 {0} 已被候选池指派或 EDC 设备映射引用，禁止删除",
                "mds.biz.equipment.stateReasonRequired",
                "状态 {0} 为停机类（UDT/SDT），必须填写原因码或备注",
                "mds.biz.equipment.reasonNotFound",
                "原因码 {0} 不存在（须先在原因码页维护）",
                "mds.biz.equipment.reasonDisabled",
                "原因码 {0} 已停用");
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.of(
                "mds.biz.equipment.referencedNoDelete",
                "Equipment {0} is referenced by assign pools or EDC equip maps, delete forbidden",
                "mds.biz.equipment.stateReasonRequired",
                "State {0} is downtime (UDT/SDT): reason code or remark is required",
                "mds.biz.equipment.reasonNotFound",
                "Reason code {0} not found (maintain it on the reason-code page first)",
                "mds.biz.equipment.reasonDisabled",
                "Reason code {0} is disabled");
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                // 设备大类：行业口径定稿 8 类（SEMI SPE / SEAJ 设备索引 + MES 实操校准：
                // UTILITY+环境监控合并为 FACILITY；TOOL 行业属 Durable/Tooling 域，本期台账占位）
                new DictDef("mds.equip_kind", "设备大类", List.of(
                        new ItemDef("PROCESS", "工艺设备（核心机台）", 10),
                        new ItemDef("METRO", "量测检测", 20),
                        new ItemDef("TEST", "测试（中测/FT）", 30),
                        new ItemDef("ASSY", "封装", 40),
                        new ItemDef("MATERIAL", "物料搬运/仓储", 50),
                        new ItemDef("FACILITY", "厂务/公用工程", 60),
                        new ItemDef("TOOL", "工装/治具", 70),
                        new ItemDef("OTHER", "其他", 90))),
                // 设备细类：大类的二级分类（值域与 EquipmentClassAdminService.KIND_CLASSES 守门一致；
                // MATERIAL 组含本项目 AMHS 核心子系统 OHS/OHB/NTB）
                new DictDef("mds.equip_class", "设备细类", List.of(
                        new ItemDef("ETCH", "刻蚀机（工艺）", 10),
                        new ItemDef("DEP", "薄膜沉积 CVD/PVD/ALD/EPI（工艺）", 20),
                        new ItemDef("IMP", "离子注入（工艺）", 30),
                        new ItemDef("LITHO", "光刻 Scanner/Coater/Developer（工艺）", 40),
                        new ItemDef("CLEAN", "清洗机（工艺）", 50),
                        new ItemDef("THERMAL", "热工艺 氧化/扩散/退火（工艺）", 60),
                        new ItemDef("CMP", "化学机械研磨（工艺）", 70),
                        new ItemDef("PLATING", "电镀（工艺）", 80),
                        new ItemDef("RTP", "快速热处理（工艺）", 90),
                        new ItemDef("CDSEM", "关键尺寸量测（量测）", 110),
                        new ItemDef("AFM", "原子力显微镜（量测）", 120),
                        new ItemDef("EL", "椭偏（量测）", 130),
                        new ItemDef("WAT", "晶圆电性测试（量测）", 140),
                        new ItemDef("INSPECT", "光学缺陷检测（检测）", 150),
                        new ItemDef("REVIEW", "缺陷复检（检测）", 160),
                        new ItemDef("PARTICLE", "粒子检测（检测）", 170),
                        new ItemDef("PROBER", "探针台（中测）", 210),
                        new ItemDef("TESTER", "测试机 ATE（测试）", 220),
                        new ItemDef("HANDLER", "分选机（FT）", 230),
                        new ItemDef("BURNIN", "老化测试（测试）", 240),
                        new ItemDef("GRIND", "减薄（封装）", 310),
                        new ItemDef("SAW", "划片（封装）", 320),
                        new ItemDef("DA", "固晶（封装）", 330),
                        new ItemDef("WB", "焊线（封装）", 340),
                        new ItemDef("MOLD", "塑封（封装）", 350),
                        new ItemDef("MARK", "激光打标（封装）", 360),
                        new ItemDef("SING", "切单（封装）", 370),
                        new ItemDef("STOCKER", "晶圆库（搬运）", 410),
                        new ItemDef("OHT", "空中轨道小车（搬运）", 420),
                        new ItemDef("OHS", "OHS 轨道（搬运）", 430),
                        new ItemDef("OHB", "OHB 缓存（搬运）", 440),
                        new ItemDef("NTB", "NTB 缓存（搬运）", 450),
                        new ItemDef("AGV", "自动导引车（搬运）", 460),
                        new ItemDef("ROBOT", "机械手（搬运）", 470),
                        new ItemDef("LOADER", "上下料机（搬运）", 480),
                        new ItemDef("CHILLER", "冷水机（厂务）", 510),
                        new ItemDef("PUMP", "真空泵组（厂务）", 520),
                        new ItemDef("GASBOX", "气体柜（厂务）", 530),
                        new ItemDef("WETSCRUBBER", "洗涤塔（厂务）", 540),
                        new ItemDef("FAN", "空调 FFU（厂务）", 550),
                        new ItemDef("ENV", "环境采集 温湿度/压差（监控）", 560),
                        new ItemDef("POWER", "电力监控（监控）", 570),
                        new ItemDef("GASMON", "气体监测（监控）", 580),
                        new ItemDef("CHUCK", "卡盘（治具）", 610),
                        new ItemDef("JIG", "载具治具（治具）", 620),
                        new ItemDef("FIXTURE", "夹具（治具）", 630),
                        new ItemDef("UNCLASS", "未分类（其他）", 910))),
                new DictDef("mds.equip_state", "设备状态", List.of(
                        new ItemDef("PRD", "生产（Productive）", 10),
                        new ItemDef("SBY", "待机（Standby）", 20),
                        new ItemDef("ENG", "工程（Engineering）", 30),
                        new ItemDef("SDT", "计划停机（Scheduled Down）", 40),
                        new ItemDef("UDT", "非计划停机（Unscheduled Down）", 50),
                        new ItemDef("NST", "未排程（Non-Scheduled）", 60))),
                // 通信控制模式（v2，SEMI E30 口径）：主数据声明——EAP 能否下发指令的契约态
                new DictDef("mds.equip_control_mode", "通信控制模式", List.of(
                        new ItemDef("ONLINE_REMOTE", "在线远程（EAP 可下发）", 10),
                        new ItemDef("ONLINE_LOCAL", "在线本地（EAP 监视，操作员控）", 20),
                        new ItemDef("LOCAL", "本地（未联网）", 30),
                        new ItemDef("OFFLINE", "离线", 40))),
                // 生产/工程模式（v2）：工程机台收试做批，派工侧排除
                new DictDef("mds.equip_production_mode", "生产模式", List.of(
                        new ItemDef("PRODUCTION", "生产", 10),
                        new ItemDef("ENGINEERING", "工程（试做）", 20))),
                new DictDef("mds.unit_state", "子单元状态", List.of(
                        new ItemDef("READY_TO_LOAD", "可放载具（E87）", 10),
                        new ItemDef("READY_TO_UNLOAD", "可取载具（E87）", 20),
                        new ItemDef("TRANSFER_BLOCKED", "交接阻塞（E87）", 30),
                        new ItemDef("OUT_OF_SERVICE", "停用（E87）", 40),
                        new ItemDef("IDLE", "空闲（E116）", 50),
                        new ItemDef("EXECUTING", "加工中（E157）", 60),
                        new ItemDef("BUSY", "忙碌（E116）", 70),
                        new ItemDef("DOWN", "故障", 80),
                        new ItemDef("PM", "保养中", 90))),
                new DictDef("mds.stocker_bank_type", "存储区类型", List.of(
                        new ItemDef("RAW", "原料库", 10),
                        new ItemDef("WIP", "WIP 在制品库", 20),
                        new ItemDef("FG", "成品库（Die Bank）", 30),
                        new ItemDef("SCRAP", "不良品库", 40),
                        new ItemDef("CONTROL", "控片库", 50),
                        new ItemDef("RECYCLE", "回收库", 60),
                        new ItemDef("GENERAL", "普通暂存", 90))),
                // Sorter Job 类型（V44，GAP-04 备案）：行业八类（转移/分离/合并/组合/分类/翻转），
                // 分类含四子模式（随机化/压缩/倒置/指定分布）；6 寸手动机台为主，Sorter
                // 自动化后置——本轮仅字典备案，不建域表，执行域按 itemKey 引用
                new DictDef("mds.sorter_job_type", "Sorter Job 类型", List.of(
                        new ItemDef("TRANSFER", "转移（Stocker→Stocker）", 10),
                        new ItemDef("SEPARATE", "分离（整批→多载具）", 20),
                        new ItemDef("MERGE", "合并（多载具→整批）", 30),
                        new ItemDef("COMBINE", "组合（跨产品拼载具）", 40),
                        new ItemDef("RANDOMIZE", "随机化（分类）", 50),
                        new ItemDef("COMPRESS", "压缩（分类）", 60),
                        new ItemDef("INVERT", "倒置（分类）", 70),
                        new ItemDef("ASSIGN_DIST", "指定分布（分类）", 80),
                        new ItemDef("FLIP", "翻转", 90))));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.ofEntries(
                Map.entry("equipmentClass", "cim_equipment_class"),
                Map.entry("equipment", "cim_equipment"),
                Map.entry("toolGroup", "cim_tool_group"),
                Map.entry("capability", "cim_capability"),
                Map.entry("stockerBank", "cim_stocker_bank"));
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.ofEntries(
                Map.entry("equipmentClass", MdsPermissions.EQC_UPDATE),
                Map.entry("equipment", MdsPermissions.EQUIPMENT_UPDATE),
                Map.entry("toolGroup", MdsPermissions.TOOL_GROUP_UPDATE),
                Map.entry("capability", MdsPermissions.CAPABILITY_UPDATE),
                Map.entry("stockerBank", MdsPermissions.BANK_UPDATE));
    }
}
