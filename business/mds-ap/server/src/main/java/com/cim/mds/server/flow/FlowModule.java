package com.cim.mds.server.flow;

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
 * 流程域模块（产品管理域）——制造流程 Route 口径（XML 画布 + 有向图 + 四态生命周期）、
 * 工序库（P-T-R-O 四层建模 O 层）、流程规则（V15）、ICM 继承式约束模型（V22：ContextChain
 * 三级统一指派 + KV 参数 + 参数定义 + 产品绑定）、流程导入/对比/总览、配方解算执行（V29）。
 *
 * <p>本域全部接线（权限种子/角色授权/菜单/译文/业务文案）的<b>单一事实源</b>；
 * 菜单统一挂在静态分组 {@code grp.product} 下（分组目录仍由 {@code MdsConsoleCatalog} 持有）。</p>
 *
 * <p>无 dicts、无 editLockTables——流程编辑锁（{@code lockedByOther} 系文案）为流程域
 * 内部机制，不经 {@code EditLockSupport} 白名单；配方解算可变参数维护挂 {@code mds:operation:*}。</p>
 *
 * <p>roleGrants 迁移前口径：operator = FLOW 三码（可维护不可删），viewer = FLOW_VIEW；
 * ICM 指派/KV/参数定义/产品绑定与工序库/配方解算码仅超管展开。</p>
 */
@Component
public class FlowModule implements MdsDomainModule {

    @Override
    public String key() {
        return "flow";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                // 制造流程（Route 口径；FLOW_VALIDATE 为质检角色校验特例第五码）
                new PermDef(MdsPermissions.FLOW_VIEW, "制造流程查看"),
                new PermDef(MdsPermissions.FLOW_CREATE, "制造流程新建/复制"),
                new PermDef(MdsPermissions.FLOW_UPDATE, "制造流程维护/发布"),
                new PermDef(MdsPermissions.FLOW_DELETE, "制造流程删除"),
                new PermDef(MdsPermissions.FLOW_VALIDATE, "流程参数校验（质检单独授权特例）"),
                // ICM 统一指派（ContextChain 三 scope 一张表，三层分开授权）
                new PermDef(MdsPermissions.OP_ASSIGN_VIEW, "工序默认指派查看"),
                new PermDef(MdsPermissions.OP_ASSIGN_CREATE, "工序默认指派新增"),
                new PermDef(MdsPermissions.OP_ASSIGN_UPDATE, "工序默认指派编辑"),
                new PermDef(MdsPermissions.OP_ASSIGN_DELETE, "工序默认指派删除"),
                new PermDef(MdsPermissions.FLOW_ASSIGN_VIEW, "流程级指派查看"),
                new PermDef(MdsPermissions.FLOW_ASSIGN_CREATE, "流程级指派新增"),
                new PermDef(MdsPermissions.FLOW_ASSIGN_UPDATE, "流程级指派编辑"),
                new PermDef(MdsPermissions.FLOW_ASSIGN_DELETE, "流程级指派删除"),
                new PermDef(MdsPermissions.STEP_ASSIGN_VIEW, "节点覆盖指派查看"),
                new PermDef(MdsPermissions.STEP_ASSIGN_CREATE, "节点覆盖指派新增"),
                new PermDef(MdsPermissions.STEP_ASSIGN_UPDATE, "节点覆盖指派编辑"),
                new PermDef(MdsPermissions.STEP_ASSIGN_DELETE, "节点覆盖指派删除"),
                // KV 约束参数（context 三层）
                new PermDef(MdsPermissions.OP_ATTR_VIEW, "工序 KV 参数查看"),
                new PermDef(MdsPermissions.OP_ATTR_UPDATE, "工序 KV 参数维护"),
                new PermDef(MdsPermissions.FLOW_ATTR_VIEW, "流程 KV 参数查看"),
                new PermDef(MdsPermissions.FLOW_ATTR_UPDATE, "流程 KV 参数维护"),
                new PermDef(MdsPermissions.STEP_ATTR_VIEW, "节点 KV 参数查看"),
                new PermDef(MdsPermissions.STEP_ATTR_UPDATE, "节点 KV 参数维护"),
                // 参数定义字典 / 产品绑定
                new PermDef(MdsPermissions.PARAM_DEF_VIEW, "参数定义查看"),
                new PermDef(MdsPermissions.PARAM_DEF_CREATE, "参数定义新建"),
                new PermDef(MdsPermissions.PARAM_DEF_UPDATE, "参数定义编辑"),
                new PermDef(MdsPermissions.PARAM_DEF_DELETE, "参数定义删除"),
                new PermDef(MdsPermissions.PRODUCT_FLOW_VIEW, "产品绑定查看"),
                new PermDef(MdsPermissions.PRODUCT_FLOW_CREATE, "产品绑定/换版"),
                new PermDef(MdsPermissions.PRODUCT_FLOW_UPDATE, "产品覆盖维护"),
                new PermDef(MdsPermissions.PRODUCT_FLOW_DELETE, "产品解绑"),
                // 工序库（P-T-R-O 四层 O 层）
                new PermDef(MdsPermissions.OPERATION_VIEW, "工序库查看"),
                new PermDef(MdsPermissions.OPERATION_CREATE, "工序新建/复制"),
                new PermDef(MdsPermissions.OPERATION_UPDATE, "工序维护/生命周期"),
                new PermDef(MdsPermissions.OPERATION_DELETE, "工序删除"),
                // 配方解算（V29）
                new PermDef(MdsPermissions.RECIPE_RESOLVE, "配方解算执行"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(
                        MdsPermissions.FLOW_VIEW, MdsPermissions.FLOW_CREATE, MdsPermissions.FLOW_UPDATE),
                MdsRoles.VIEWER, List.of(
                        MdsPermissions.FLOW_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // —— 制造流程（Route 口径：XML 画布为源 + 拖拽编辑 + 图校验发布）——
        m.add(new MenuDef("flows", "grp.product", MenuType.MENU, "/flows", "FlowPage",
                "mds.nav.flows", "tree", MdsPermissions.FLOW_VIEW, 35));
        m.add(new MenuDef("btn.flow.create", "flows", MenuType.BUTTON, null, null,
                "mds.nav.flows.action.create", null, MdsPermissions.FLOW_CREATE, 10));
        m.add(new MenuDef("btn.flow.save", "flows", MenuType.BUTTON, null, null,
                "mds.nav.flows.action.save", null, MdsPermissions.FLOW_UPDATE, 20));
        m.add(new MenuDef("btn.flow.publish", "flows", MenuType.BUTTON, null, null,
                "mds.nav.flows.action.publish", null, MdsPermissions.FLOW_UPDATE, 30));
        m.add(new MenuDef("btn.flow.delete", "flows", MenuType.BUTTON, null, null,
                "mds.nav.flows.action.delete", null, MdsPermissions.FLOW_DELETE, 40));
        // —— 流程规则（V15：独立规则层，锚定版本族，evaluate 契约供 MES/MCS）——
        m.add(new MenuDef("flowRules", "grp.product", MenuType.MENU, "/flow-rules", "FlowRulePage",
                "mds.nav.flowRules", "branch", MdsPermissions.FLOW_VIEW, 40));
        m.add(new MenuDef("btn.flowRule.create", "flowRules", MenuType.BUTTON, null, null,
                "mds.nav.flowRules.action.create", null, MdsPermissions.FLOW_UPDATE, 10));
        m.add(new MenuDef("btn.flowRule.save", "flowRules", MenuType.BUTTON, null, null,
                "mds.nav.flowRules.action.save", null, MdsPermissions.FLOW_UPDATE, 20));
        m.add(new MenuDef("btn.flowRule.delete", "flowRules", MenuType.BUTTON, null, null,
                "mds.nav.flowRules.action.delete", null, MdsPermissions.FLOW_UPDATE, 30));
        // —— 工序库（V20：P-T-R-O 四层建模 O 层；Operation 独立主数据，跨路线复用）——
        m.add(new MenuDef("operations", "grp.product", MenuType.MENU, "/operations", "OperationsPage",
                "mds.nav.operations", "layers", MdsPermissions.OPERATION_VIEW, 30));
        m.add(new MenuDef("btn.operation.create", "operations", MenuType.BUTTON, null, null,
                "mds.nav.operations.action.create", null, MdsPermissions.OPERATION_CREATE, 10));
        m.add(new MenuDef("btn.operation.update", "operations", MenuType.BUTTON, null, null,
                "mds.nav.operations.action.update", null, MdsPermissions.OPERATION_UPDATE, 20));
        m.add(new MenuDef("btn.operation.delete", "operations", MenuType.BUTTON, null, null,
                "mds.nav.operations.action.delete", null, MdsPermissions.OPERATION_DELETE, 30));
        // —— ICM 继承式约束模型（V22：ContextChain 三级 + 统一指派 + KV + 校验闸）——
        m.add(new MenuDef("stepParams", "grp.product", MenuType.MENU, "/step-params", "StepParamPage",
                "mds.nav.stepParams", "sliders", MdsPermissions.STEP_ASSIGN_VIEW, 36));
        m.add(new MenuDef("paramDefs", "grp.product", MenuType.MENU, "/param-defs", "ParamDefPage",
                "mds.nav.paramDefs", "list", MdsPermissions.PARAM_DEF_VIEW, 25));
        m.add(new MenuDef("flowCompare", "grp.product", MenuType.MENU, "/flow-compare", "FlowComparePage",
                "mds.nav.flowCompare", "columns", MdsPermissions.FLOW_VIEW, 42));
        // —— 产品↔流程绑定（动线第 8 步：流程建模/激活之后才可绑，FROZEN+VALID 可预绑）——
        m.add(new MenuDef("productFlows", "grp.product", MenuType.MENU, "/product-bindings", "ProductFlowPage",
                "mds.nav.productFlows", "link", MdsPermissions.PRODUCT_FLOW_VIEW, 38));
        m.add(new MenuDef("flowImport", "grp.product", MenuType.MENU, "/flow-import", "FlowImportPage",
                "mds.nav.flowImport", "upload", MdsPermissions.FLOW_VIEW, 41));
        // —— 流程总览（P3-4：MainProcessFlowOverAll 等价，前端实时推导不落库）——
        m.add(new MenuDef("flowOverview", "grp.product", MenuType.MENU, "/flow-overview", "FlowOverviewPage",
                "mds.nav.flowOverview", "eye", MdsPermissions.FLOW_VIEW, 43));
        // —— 配方解算（V29：解算契约执行页；可变参数维护在工序库详情）——
        m.add(new MenuDef("recipeResolve", "grp.product", MenuType.MENU, "/recipe-resolve", "RecipeResolvePage",
                "mds.nav.recipeResolve", "robot", MdsPermissions.RECIPE_RESOLVE, 45));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.flows", "制造流程", "Flows"),
                new TextDef("mds.nav.flows.action.create", "制造流程·新建", "Flow · create"),
                new TextDef("mds.nav.flows.action.save", "制造流程·维护", "Flow · save"),
                new TextDef("mds.nav.flows.action.publish", "制造流程·发布", "Flow · publish"),
                new TextDef("mds.nav.flows.action.delete", "制造流程·删除", "Flow · delete"),
                new TextDef("mds.nav.flowRules", "流程规则", "Flow rules"),
                new TextDef("mds.nav.flowRules.action.create", "流程规则·新建", "Flow rule · create"),
                new TextDef("mds.nav.flowRules.action.save", "流程规则·维护", "Flow rule · save"),
                new TextDef("mds.nav.flowRules.action.delete", "流程规则·删除", "Flow rule · delete"),
                new TextDef("mds.nav.operations", "工序库", "Operations"),
                new TextDef("mds.nav.operations.action.create", "工序·新建", "Operation · create"),
                new TextDef("mds.nav.operations.action.update", "工序·编辑", "Operation · update"),
                new TextDef("mds.nav.operations.action.delete", "工序·删除", "Operation · delete"),
                new TextDef("mds.nav.recipeResolve", "配方解算", "Recipe resolution"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.ofEntries(
            Map.entry("mds.biz.operation.opCodeDuplicate", "工序编码 {0} 已存在"),
            Map.entry("mds.biz.operation.onlyDraftOrDisabledDeletable", "仅未冻结/已禁用版本可删除（当前 {0}）"),
            Map.entry("mds.biz.operation.referencedNoDelete", "工序 {0} 已被流程步骤引用，禁止删除"),
            Map.entry("mds.biz.operation.onlyUnfrozenFreezable", "仅未冻结版本可冻结，当前状态: {0}"),
            Map.entry("mds.biz.operation.onlyFrozenUnfreezable", "仅已冻结版本可解冻，当前状态: {0}"),
            Map.entry("mds.biz.operation.onlyFrozenActivatable", "仅已冻结版本可激活，当前状态: {0}"),
            Map.entry("mds.biz.operation.onlyFrozenOrActiveDisablable", "仅冻结/生效版本可禁用，当前状态: {0}"),
            Map.entry("mds.biz.operation.referencedNoDisable", "工序 {0} 已被流程步骤引用，禁止禁用（请先调整流程引用）"),
            Map.entry("mds.biz.operation.opTypeInvalid", "opType 非法: {0}（PROCESS/INSPECT/REWORK）"),
            Map.entry("mds.biz.operation.techNotFound", "工艺技术不存在: {0}"),
            Map.entry("mds.biz.operation.paramNotDefined", "参数 {0} 未在参数定义注册或已停用"),
            Map.entry("mds.biz.operation.paramScopeNotAllowed", "参数 {0} 未开放 OPERATION 层（检查参数定义 scopes）"),
            Map.entry("mds.biz.operation.overrideLevelInvalid", "覆盖层级非法: {0}（NONE/LOT/WAFER/SLOT）"),
            Map.entry("mds.biz.operation.paramDuplicate", "参数 {0} 在同一工序内重复"),
            Map.entry("mds.biz.operation.equipTypeNotFound", "设备类型不存在: {0}"),
            Map.entry("mds.biz.operation.capabilityNotFound", "设备能力不存在: {0}"),
            Map.entry("mds.biz.operation.edcPlanNotFound", "EDC 方案不存在: {0}"),
            Map.entry("mds.biz.operation.reticleNotFound", "光罩不存在: {0}"),
            Map.entry("mds.biz.bind.reticleNotFound", "光罩覆盖引用的光罩不存在: {0}"),
            Map.entry("mds.biz.flow.reworkSpecModeInvalid", "返工规格口径 {0} 无效（INHERIT/OVERRIDE）"),
            Map.entry("mds.biz.flow.qtimeWarnInvalid", "Q-time 预警提前量 {0} 无效（必须大于 0 且小于上限 {1} 分钟）"),
            Map.entry("mds.biz.flow.qtimeToolGroupNotFound", "Q-time 引用的设备组不存在: {1}（第 {0} 条）"),
            Map.entry("mds.biz.operation.qtimeMinPositive", "qtimeMin 必须为正整数: {0}"),
            Map.entry("mds.biz.operation.qtimeMaxPositive", "qtimeMax 必须为正整数: {0}"),
            Map.entry("mds.biz.operation.qtimeRange", "qtimeMin 不能大于 qtimeMax"),
            Map.entry("mds.biz.operation.inspectPlanOnly", "仅 INSPECT 工序可设置检验计划"),
            Map.entry("mds.biz.operation.samplingRateOnly", "仅 INSPECT 工序可设置抽样率"),
            Map.entry("mds.biz.operation.samplingRateRange", "samplingRate 必须在 (0, 100] 内: {0}"),
            Map.entry("mds.biz.operation.batchModeInvalid", "batchMode 非法: {0}（SERIAL/PARALLEL/BATCH）"),
            Map.entry("mds.biz.operation.batchSizePositive", "batchSize 必须为正整数: {0}"),
            Map.entry("mds.biz.operation.onlyUnfrozenEditable", "仅未冻结版本可编辑（当前 {0}）；冻结/生效版本请复制新版本修改"),
            Map.entry("mds.biz.operation.notFound", "工序不存在: {0}"),
            Map.entry("mds.biz.flow.flowCodeDuplicate", "流程编码 {0} 已存在"),
            Map.entry("mds.biz.flow.onlyDraftOrDisabledDeletable", "仅未冻结/已禁用版本可删除（当前 {0}）；生效/冻结版本请先禁用"),
            Map.entry("mds.biz.flow.canvasEmpty", "画布至少需要一个节点"),
            Map.entry("mds.biz.flow.nodeStepTypeInvalid", "第 {0} 个节点 stepType 非法: {1}"),
            Map.entry("mds.biz.flow.nodeIdDuplicate", "节点 id 重复: {0}"),
            Map.entry("mds.biz.flow.stepCodeDuplicate", "步骤编码重复: {0}"),
            Map.entry("mds.biz.flow.logicalNameDuplicate", "步骤逻辑名 flow 内重复: {0}（{1}）"),
            Map.entry("mds.biz.flow.subflowCycleRuntime", "子流程引用环（运行时兜底）: {0}"),
            Map.entry("mds.biz.flow.opRefStepTypeInvalid", "仅 PROCESS/INSPECT/REWORK 步骤可引用工序库: {0}"),
            Map.entry("mds.biz.flow.opRefNotFound", "引用的工序不存在: {0}"),
            Map.entry("mds.biz.flow.opRefNotActive", "引用的工序不是生效版本: {0}（当前 {1}）"),
            Map.entry("mds.biz.flow.inspectRefMustBeInspect", "INSPECT 步骤只能引用检验类工序: {0}"),
            Map.entry("mds.biz.flow.equipTypeNotFound", "设备类型不存在: {0}"),
            Map.entry("mds.biz.flow.capabilityNotFound", "设备能力不存在: {0}（步骤 {1}）"),
            Map.entry("mds.biz.flow.subflowRefRequired", "子流程节点 {0} 未指定引用流程（flowRef）"),
            Map.entry("mds.biz.flow.flowRefNotFound", "引用的流程不存在: {0}"),
            Map.entry("mds.biz.flow.flowRefOnlySubflow", "仅 SUBFLOW 节点可设置 flowRef: {0}"),
            Map.entry("mds.biz.flow.batchModeInvalid", "步骤 {0} 的 batchMode 非法: {1}（SERIAL/PARALLEL/BATCH）"),
            Map.entry("mds.biz.flow.batchSizePositive", "步骤 {0} 的 batchSize 必须为正整数: {1}"),
            Map.entry("mds.biz.flow.npwLimitPositive", "步骤 {0} 的 npwLimit 必须为正整数: {1}"),
            Map.entry("mds.biz.flow.generateOpsRequired", "请提供至少一个工序编码（operationCodes）"),
            Map.entry("mds.biz.import.hasErrors", "导入文件存在 {0} 处错误，请修正后重试（dryRun 预览可见明细）"),
            Map.entry("mds.biz.flow.importNotEditable", "流程 {0} 当前状态 {1} 不可导入覆盖（仅 UNFROZEN）"),
            Map.entry("mds.biz.flow.importLockedByOther", "流程 {0} 正被 {1} 锁定编辑，不可导入覆盖"),
            Map.entry("mds.biz.flow.importFlowMissing", "流程编码不存在且未出现在流程 sheet: {0}"),
            Map.entry("mds.biz.flow.binTypeInvalid", "步骤 {0} 的 bin {1} 类型非法: {2}（PASS/FAIL）"),
            Map.entry("mds.biz.flow.binCodeDuplicate", "步骤 {0} 的 bin 编码重复: {1}"),
            Map.entry("mds.biz.flow.inspectPlanOnly", "仅 INSPECT 节点可设置检验计划: {0}"),
            Map.entry("mds.biz.flow.samplingRateOnly", "仅 INSPECT 节点可设置抽样率: {0}"),
            Map.entry("mds.biz.flow.samplingRateRange", "步骤 {0} 的 samplingRate 必须在 (0, 100] 内: {1}"),
            Map.entry("mds.biz.flow.qtimeNodeNotFound", "第 {0} 条跨站 Q-time 引用了不存在的节点"),
            Map.entry("mds.biz.flow.qtimeSelfSite", "跨站 Q-time 不允许 from 与 to 相同"),
            Map.entry("mds.biz.flow.qtimeMaxPositive", "第 {0} 条跨站 Q-time 的 maxMinutes 必须为正整数: {1}"),
            Map.entry("mds.biz.flow.qtimeActionInvalid", "第 {0} 条跨站 Q-time 的 action 非法: {1}（HOLD/SCRAP）"),
            Map.entry("mds.biz.flow.qtimeDuplicate", "跨站 Q-time 重复（相同起止站）: {0} → {1}"),
            Map.entry("mds.biz.flow.edgeSelfLoop", "第 {0} 条边不允许自环"),
            Map.entry("mds.biz.flow.edgeNodeNotFound", "第 {0} 条边端点引用了不存在的节点"),
            Map.entry("mds.biz.flow.edgeTypeInvalid", "第 {0} 条边 edgeType 非法: {1}"),
            Map.entry("mds.biz.flow.structuralEdgeMainOnly", "SPLIT/MERGE 节点的出入边只能是 MAIN（边 {0}: {1}）"),
            Map.entry("mds.biz.flow.decisionEdgePassFail", "DECISION 节点出边只能是 PASS/FAIL（边 {0}: {1}）"),
            Map.entry("mds.biz.flow.plainEdgeMainRework", "非 DECISION 节点出边只能是 MAIN/REWORK（边 {0}: {1}）"),
            Map.entry("mds.biz.flow.conditionNotInBins", "步骤 {0} 的出边条件 {1} 不在其 bin 词表内（可用: {2}）"),
            Map.entry("mds.biz.flow.onlyUnfrozenFreezable", "仅未冻结版本可冻结，当前状态: {0}"),
            Map.entry("mds.biz.flow.validateFailFreeze", "流程校验未通过，不能冻结: {0}"),
            Map.entry("mds.biz.flow.onlyFrozenUnfreezable", "仅已冻结版本可解冻，当前状态: {0}"),
            Map.entry("mds.biz.flow.onlyFrozenActivatable", "仅已冻结版本可激活，当前状态: {0}"),
            Map.entry("mds.biz.flow.validateFailActivate", "流程校验未通过，不能激活: {0}"),
            Map.entry("mds.biz.flow.onlyFrozenOrActiveDisablable", "仅冻结/生效版本可禁用，当前状态: {0}"),
            Map.entry("mds.biz.flow.notFound", "流程不存在: {0}"),
            Map.entry("mds.biz.flow.onlyUnfrozenEditable", "仅未冻结（UNFROZEN）版本可修改（当前 {0}）；冻结/生效版本的修改请先复制为新版本"),
            Map.entry("mds.biz.flow.techNotFound", "制程技术不存在: {0}"),
            Map.entry("mds.biz.flow.notInteger", "步骤 {0} 的 {1} 不是整数: {2}"),
            Map.entry("mds.biz.flow.notDecimal", "步骤 {0} 的 {1} 不是数字: {2}"),
            Map.entry("mds.biz.flow.qtimeMinMax", "步骤 {0} 的 qtimeMin（{1}）不能大于 qtimeMax（{2}）"),
            Map.entry("mds.biz.flow.flowKindInvalid", "flowKind 非法: {0}（MAIN/SUB）"),
            Map.entry("mds.biz.flow.lockedByOther", "流程正在被 {0} 编辑（编辑锁占用中），请稍后再试"),
            Map.entry("mds.biz.flow.unlockByOther", "仅锁定人本人可释放编辑锁（当前锁定人: {0}）"),
            Map.entry("mds.biz.flow.overrideReadOnly", "非 UNFROZEN（当前 {0}）流程的覆盖数据只读；要修改请先复制为新版本"),
            Map.entry("mds.biz.flow.activateRequiresValid", "生效前必须通过参数校验（validate_state 必须为 VALID；当前 {0}），请先执行校验"),
            Map.entry("mds.biz.flow.disableHasActiveBinding", "流程版本族 {0} 存在 ACTIVE 产品绑定，请先解绑再禁用"),
            Map.entry("mds.biz.assign.notFound", "指派行不存在: {0}"),
            Map.entry("mds.biz.assign.duplicate", "候选池行重复: {0}（同上下文/类型/引用/优先级）"),
            Map.entry("mds.biz.assign.typeInvalid", "assignType 非法: {0}（GROUP/EQUIP/CLASS）"),
            Map.entry("mds.biz.assign.refRequired", "assignRef 不能为空"),
            Map.entry("mds.biz.assign.groupNotFound", "机台组不存在或已停用: {0}"),
            Map.entry("mds.biz.assign.equipmentNotFound", "机台不存在或已停用: {0}"),
            Map.entry("mds.biz.assign.classNotFound", "机型不存在: {0}"),
            Map.entry("mds.biz.assign.recipeRuleInvalid", "recipeRule 非法: {0}（FIXED/GENERATE/EXACT_MATCH）"),
            Map.entry("mds.biz.assign.fixedRecipeRequired", "recipe_rule=FIXED 时 recipe_ref 必填"),
            Map.entry("mds.biz.assign.recipeMatchJsonInvalid", "recipe_match 不是合法 JSON"),
            Map.entry("mds.biz.assign.scopeInvalid", "scopeType 非法: {0}（OPERATION/FLOW/STEP）"),
            Map.entry("mds.biz.assign.opScopeNeedsOpCode", "scope=OPERATION 需要指定工序编码"),
            Map.entry("mds.biz.assign.opScopeContextDirty", "scope=OPERATION 行不允许携带流程/节点上下文"),
            Map.entry("mds.biz.assign.flowScopeContextDirty", "scope=FLOW 行只允许流程上下文（step_id 必须为空）"),
            Map.entry("mds.biz.assign.stepScopeContextDirty", "scope=STEP 行必须同时指定流程与节点上下文"),
            Map.entry("mds.biz.assign.stepNotFound", "节点不存在: {0}（请重新保存画布后重试）"),
            Map.entry("mds.biz.attr.keyNotDefined", "参数 {0} 未在参数定义字典注册或已停用"),
            Map.entry("mds.biz.attr.scopeNotAllowed", "参数 {0} 不允许配置在 {1} 层（检查参数定义 scopes）"),
            Map.entry("mds.biz.paramDef.notFound", "参数定义不存在: {0}"),
            Map.entry("mds.biz.paramDef.duplicate", "参数键 {0} 已存在"),
            Map.entry("mds.biz.paramDef.referencedNoDelete", "参数 {0} 已被 KV 值行引用，禁止删除"),
            Map.entry("mds.biz.paramDef.valueTypeInvalid", "valueType 非法: {0}（STRING/INT/DECIMAL/BOOLEAN/ENUM/JSON）"),
            Map.entry("mds.biz.paramDef.enumDictRequired", "valueType=ENUM 时 enumDict 必填"),
            Map.entry("mds.biz.paramDef.scopeInvalid", "scope 非法: {0}（OPERATION/FLOW/STEP）"),
            Map.entry("mds.biz.bind.paramRequired", "productCode/flowFamilyCode/flowVersionNo 均必填"),
            Map.entry("mds.biz.bind.productNotFound", "产品不存在: {0}"),
            Map.entry("mds.biz.bind.flowVersionNotFound", "流程版本不存在: {0} V{1}"),
            Map.entry("mds.biz.bind.versionNotBindable", "该流程版本不可绑定（须 ACTIVE 或 FROZEN+VALID；当前 {0}/{1}）"),
            Map.entry("mds.biz.bind.npwNotBindable", "NPW 产品不可绑定产品流程: {0}"),
            Map.entry("mds.biz.bind.notFound", "绑定不存在: {0}"),
            Map.entry("mds.biz.bind.notActive", "仅 ACTIVE 绑定可解绑（当前 {0}）"));
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.ofEntries(
            Map.entry("mds.biz.operation.opCodeDuplicate", "Operation code {0} already exists"),
            Map.entry("mds.biz.operation.onlyDraftOrDisabledDeletable",
                    "Only unfrozen or disabled versions can be deleted (current: {0})"),
            Map.entry("mds.biz.operation.referencedNoDelete",
                    "Operation {0} is referenced by flow steps and cannot be deleted"),
            Map.entry("mds.biz.operation.onlyUnfrozenFreezable", "Only unfrozen versions can be frozen (current: {0})"),
            Map.entry("mds.biz.operation.onlyFrozenUnfreezable", "Only frozen versions can be unfrozen (current: {0})"),
            Map.entry("mds.biz.operation.onlyFrozenActivatable", "Only frozen versions can be activated (current: {0})"),
            Map.entry("mds.biz.operation.onlyFrozenOrActiveDisablable",
                    "Only frozen or active versions can be disabled (current: {0})"),
            Map.entry("mds.biz.operation.referencedNoDisable",
                    "Operation {0} is referenced by flow steps and cannot be disabled (adjust the flow reference first)"),
            Map.entry("mds.biz.operation.opTypeInvalid", "Invalid opType: {0} (PROCESS/INSPECT/REWORK)"),
            Map.entry("mds.biz.operation.techNotFound", "Technology does not exist: {0}"),
            Map.entry("mds.biz.operation.paramNotDefined",
                    "Param {0} is not registered in param definitions or is disabled"),
            Map.entry("mds.biz.operation.paramScopeNotAllowed",
                    "Param {0} does not allow the OPERATION layer (check param definition scopes)"),
            Map.entry("mds.biz.operation.equipTypeNotFound", "Equipment type does not exist: {0}"),
            Map.entry("mds.biz.operation.capabilityNotFound", "Equipment capability does not exist: {0}"),
            Map.entry("mds.biz.operation.edcPlanNotFound", "EDC plan does not exist: {0}"),
            Map.entry("mds.biz.operation.reticleNotFound", "Reticle does not exist: {0}"),
            Map.entry("mds.biz.bind.reticleNotFound", "Reticle referenced by product override does not exist: {0}"),
            Map.entry("mds.biz.flow.reworkSpecModeInvalid", "Rework spec mode {0} is invalid (INHERIT/OVERRIDE)"),
            Map.entry("mds.biz.flow.qtimeWarnInvalid", "Q-time warn-before {0} is invalid (must be > 0 and < limit {1} minutes)"),
            Map.entry("mds.biz.flow.qtimeToolGroupNotFound", "Q-time tool group not found: {1} (entry {0})"),
            Map.entry("mds.biz.operation.qtimeMinPositive", "qtimeMin must be a positive integer: {0}"),
            Map.entry("mds.biz.operation.qtimeMaxPositive", "qtimeMax must be a positive integer: {0}"),
            Map.entry("mds.biz.operation.qtimeRange", "qtimeMin cannot be greater than qtimeMax"),
            Map.entry("mds.biz.operation.inspectPlanOnly", "Only INSPECT operations can have an inspect plan"),
            Map.entry("mds.biz.operation.samplingRateOnly", "Only INSPECT operations can have a sampling rate"),
            Map.entry("mds.biz.operation.samplingRateRange", "samplingRate must be in (0, 100]: {0}"),
            Map.entry("mds.biz.operation.batchModeInvalid", "Invalid batchMode: {0} (SERIAL/PARALLEL/BATCH)"),
            Map.entry("mds.biz.operation.batchSizePositive", "batchSize must be a positive integer: {0}"),
            Map.entry("mds.biz.operation.onlyUnfrozenEditable",
                    "Only unfrozen versions are editable (current: {0}); copy a new version to modify frozen or active ones"),
            Map.entry("mds.biz.operation.notFound", "Operation not found: {0}"),
            Map.entry("mds.biz.flow.flowCodeDuplicate", "Flow code {0} already exists"),
            Map.entry("mds.biz.flow.onlyDraftOrDisabledDeletable",
                    "Only unfrozen or disabled versions can be deleted (current: {0}); disable active or frozen versions first"),
            Map.entry("mds.biz.flow.canvasEmpty", "Canvas requires at least one node"),
            Map.entry("mds.biz.flow.nodeStepTypeInvalid", "Node #{0} has invalid stepType: {1}"),
            Map.entry("mds.biz.flow.nodeIdDuplicate", "Duplicate node id: {0}"),
            Map.entry("mds.biz.flow.stepCodeDuplicate", "Duplicate step code: {0}"),
            Map.entry("mds.biz.flow.logicalNameDuplicate", "Step logical name duplicated in flow: {0} ({1})"),
            Map.entry("mds.biz.flow.subflowCycleRuntime", "Subflow reference cycle (runtime guard): {0}"),
            Map.entry("mds.biz.flow.opRefStepTypeInvalid",
                    "Only PROCESS/INSPECT/REWORK steps can reference the operation library: {0}"),
            Map.entry("mds.biz.flow.opRefNotFound", "Referenced operation does not exist: {0}"),
            Map.entry("mds.biz.flow.opRefNotActive", "Referenced operation is not ACTIVE: {0} (current: {1})"),
            Map.entry("mds.biz.flow.inspectRefMustBeInspect", "INSPECT step can only reference an INSPECT operation: {0}"),
            Map.entry("mds.biz.flow.equipTypeNotFound", "Equipment type does not exist: {0}"),
            Map.entry("mds.biz.flow.capabilityNotFound", "Equipment capability does not exist: {0} (step {1})"),
            Map.entry("mds.biz.flow.subflowRefRequired", "Subflow node {0} is missing a flow reference (flowRef)"),
            Map.entry("mds.biz.flow.flowRefNotFound", "Referenced flow does not exist: {0}"),
            Map.entry("mds.biz.flow.flowRefOnlySubflow", "Only SUBFLOW nodes can set flowRef: {0}"),
            Map.entry("mds.biz.flow.batchModeInvalid", "Step {0} has invalid batchMode: {1} (SERIAL/PARALLEL/BATCH)"),
            Map.entry("mds.biz.flow.batchSizePositive", "Step {0} batchSize must be a positive integer: {1}"),
            Map.entry("mds.biz.flow.npwLimitPositive", "Step {0} npwLimit must be a positive integer: {1}"),
            Map.entry("mds.biz.flow.generateOpsRequired", "At least one operation code is required (operationCodes)"),
            Map.entry("mds.biz.import.hasErrors", "Import file has {0} errors; fix them first (see dryRun preview)"),
            Map.entry("mds.biz.flow.importNotEditable", "Flow {0} is {1}, not importable (UNFROZEN only)"),
            Map.entry("mds.biz.flow.importLockedByOther", "Flow {0} is locked by {1}, not importable"),
            Map.entry("mds.biz.flow.importFlowMissing", "Flow code not found in file or DB: {0}"),
            Map.entry("mds.biz.flow.binTypeInvalid", "Step {0} bin {1} has invalid type: {2} (PASS/FAIL)"),
            Map.entry("mds.biz.flow.binCodeDuplicate", "Step {0} has duplicate bin code: {1}"),
            Map.entry("mds.biz.flow.inspectPlanOnly", "Only INSPECT nodes can set an inspect plan: {0}"),
            Map.entry("mds.biz.flow.samplingRateOnly", "Only INSPECT nodes can set a sampling rate: {0}"),
            Map.entry("mds.biz.flow.samplingRateRange", "Step {0} samplingRate must be in (0, 100]: {1}"),
            Map.entry("mds.biz.flow.qtimeNodeNotFound", "Cross-station Q-time #{0} references a nonexistent node"),
            Map.entry("mds.biz.flow.qtimeSelfSite", "Cross-station Q-time cannot have identical from and to"),
            Map.entry("mds.biz.flow.qtimeMaxPositive",
                    "Cross-station Q-time #{0} maxMinutes must be a positive integer: {1}"),
            Map.entry("mds.biz.flow.qtimeActionInvalid", "Cross-station Q-time #{0} has invalid action: {1} (HOLD/SCRAP)"),
            Map.entry("mds.biz.flow.qtimeDuplicate", "Duplicate cross-station Q-time (same from/to): {0} -> {1}"),
            Map.entry("mds.biz.flow.edgeSelfLoop", "Edge #{0} is a self loop"),
            Map.entry("mds.biz.flow.edgeNodeNotFound", "Edge #{0} references nonexistent nodes"),
            Map.entry("mds.biz.flow.edgeTypeInvalid", "Edge #{0} has invalid edgeType: {1}"),
            Map.entry("mds.biz.flow.structuralEdgeMainOnly", "SPLIT/MERGE edges must be MAIN (edge {0}: {1})"),
            Map.entry("mds.biz.flow.decisionEdgePassFail", "DECISION outgoing edges must be PASS/FAIL (edge {0}: {1})"),
            Map.entry("mds.biz.flow.plainEdgeMainRework", "Non-DECISION outgoing edges must be MAIN/REWORK (edge {0}: {1})"),
            Map.entry("mds.biz.flow.conditionNotInBins",
                    "Step {0} edge condition {1} is not in its bin list (available: {2})"),
            Map.entry("mds.biz.flow.onlyUnfrozenFreezable", "Only unfrozen versions can be frozen (current: {0})"),
            Map.entry("mds.biz.flow.validateFailFreeze", "Flow validation failed, cannot freeze: {0}"),
            Map.entry("mds.biz.flow.onlyFrozenUnfreezable", "Only frozen versions can be unfrozen (current: {0})"),
            Map.entry("mds.biz.flow.onlyFrozenActivatable", "Only frozen versions can be activated (current: {0})"),
            Map.entry("mds.biz.flow.validateFailActivate", "Flow validation failed, cannot activate: {0}"),
            Map.entry("mds.biz.flow.onlyFrozenOrActiveDisablable",
                    "Only frozen or active versions can be disabled (current: {0})"),
            Map.entry("mds.biz.flow.notFound", "Flow not found: {0}"),
            Map.entry("mds.biz.flow.onlyUnfrozenEditable",
                    "Only UNFROZEN versions are editable (current: {0}); copy a new version to modify frozen or active ones"),
            Map.entry("mds.biz.flow.techNotFound", "Technology does not exist: {0}"),
            Map.entry("mds.biz.flow.notInteger", "Step {0} field {1} is not an integer: {2}"),
            Map.entry("mds.biz.flow.notDecimal", "Step {0} field {1} is not a number: {2}"),
            Map.entry("mds.biz.flow.qtimeMinMax", "Step {0} qtimeMin ({1}) cannot be greater than qtimeMax ({2})"),
            Map.entry("mds.biz.flow.flowKindInvalid", "Invalid flowKind: {0} (MAIN/SUB)"),
            Map.entry("mds.biz.flow.lockedByOther", "Flow is being edited by {0} (edit lock held), please retry later"),
            Map.entry("mds.biz.flow.unlockByOther", "Only the lock owner can release the edit lock (current owner: {0})"),
            Map.entry("mds.biz.flow.overrideReadOnly", "Override data is read-only unless the flow is UNFROZEN (current: {0}); copy a new version to modify"),
            Map.entry("mds.biz.flow.activateRequiresValid", "Validation must pass before activation (validate_state must be VALID; current: {0}). Run validate first"),
            Map.entry("mds.biz.flow.disableHasActiveBinding", "Flow family {0} has ACTIVE product bindings; unbind before disabling"),
            Map.entry("mds.biz.assign.notFound", "Assign row not found: {0}"),
            Map.entry("mds.biz.assign.duplicate", "Duplicate candidate row: {0} (same context/type/ref/priority)"),
            Map.entry("mds.biz.assign.typeInvalid", "Invalid assignType: {0} (GROUP/EQUIP/CLASS)"),
            Map.entry("mds.biz.assign.refRequired", "assignRef is required"),
            Map.entry("mds.biz.assign.groupNotFound", "Tool group not found or disabled: {0}"),
            Map.entry("mds.biz.assign.equipmentNotFound", "Equipment not found or disabled: {0}"),
            Map.entry("mds.biz.assign.classNotFound", "Equipment class not found: {0}"),
            Map.entry("mds.biz.assign.recipeRuleInvalid", "Invalid recipeRule: {0} (FIXED/GENERATE/EXACT_MATCH)"),
            Map.entry("mds.biz.assign.fixedRecipeRequired", "recipe_ref is required when recipe_rule=FIXED"),
            Map.entry("mds.biz.assign.recipeMatchJsonInvalid", "recipe_match is not valid JSON"),
            Map.entry("mds.biz.assign.scopeInvalid", "Invalid scopeType: {0} (OPERATION/FLOW/STEP)"),
            Map.entry("mds.biz.assign.opScopeNeedsOpCode", "scope=OPERATION requires an operation code"),
            Map.entry("mds.biz.assign.opScopeContextDirty", "scope=OPERATION rows must not carry flow/step context"),
            Map.entry("mds.biz.assign.flowScopeContextDirty", "scope=FLOW rows allow flow context only (step_id must be empty)"),
            Map.entry("mds.biz.assign.stepScopeContextDirty", "scope=STEP rows require both flow and step context"),
            Map.entry("mds.biz.assign.stepNotFound", "Node not found: {0} (save the canvas and retry)"),
            Map.entry("mds.biz.attr.keyNotDefined", "Param {0} is not registered in param definitions or is disabled"),
            Map.entry("mds.biz.attr.scopeNotAllowed", "Param {0} is not allowed at context {1} (check param definition scopes)"),
            Map.entry("mds.biz.paramDef.notFound", "Param definition not found: {0}"),
            Map.entry("mds.biz.paramDef.duplicate", "Param key {0} already exists"),
            Map.entry("mds.biz.paramDef.referencedNoDelete", "Param {0} is referenced by KV rows and cannot be deleted"),
            Map.entry("mds.biz.paramDef.valueTypeInvalid", "Invalid valueType: {0} (STRING/INT/DECIMAL/BOOLEAN/ENUM/JSON)"),
            Map.entry("mds.biz.paramDef.enumDictRequired", "enumDict is required when valueType=ENUM"),
            Map.entry("mds.biz.paramDef.scopeInvalid", "Invalid scope: {0} (OPERATION/FLOW/STEP)"),
            Map.entry("mds.biz.bind.paramRequired", "productCode/flowFamilyCode/flowVersionNo are all required"),
            Map.entry("mds.biz.bind.productNotFound", "Product not found: {0}"),
            Map.entry("mds.biz.bind.flowVersionNotFound", "Flow version not found: {0} V{1}"),
            Map.entry("mds.biz.bind.versionNotBindable", "This flow version is not bindable (requires ACTIVE or FROZEN+VALID; current {0}/{1})"),
            Map.entry("mds.biz.bind.npwNotBindable", "NPW product cannot bind product flows: {0}"),
            Map.entry("mds.biz.bind.notFound", "Binding not found: {0}"),
            Map.entry("mds.biz.bind.notActive", "Only ACTIVE bindings can be unbound (current: {0})"));
    }
}
