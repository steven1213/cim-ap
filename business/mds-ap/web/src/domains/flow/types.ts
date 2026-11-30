// 制造流程域领域类型（R4 域自注册；与后端 flow 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

// ================================================================ 制造流程（Flow，Route 口径）

export type OperationStatus = 'UNFROZEN' | 'FROZEN' | 'ACTIVE' | 'DISABLED';


export interface OperationView {
  id: string;
  opCode: string;
  opName: string;
  /** PROCESS 加工 / INSPECT 检验 / REWORK 返工（业务工序三类；结构工件不入库）。 */
  opType: 'PROCESS' | 'INSPECT' | 'REWORK';
  techCode?: string | null;
  status: OperationStatus;
  opFamilyCode?: string | null;
  versionNo?: number | null;
  recipeRef?: string | null;
  equipType?: string | null;
  /** 默认能力需求（AMAT 口径：经设备能力关联匹配可加工设备；可空=通用）。 */
  capabilityCode?: string | null;
  /** 默认 EDC Plan 引用码（采数规则属 MES/EDA 域，MDS 仅存引用）。 */
  edcPlanCode?: string | null;
  qtimeMin?: number | null;
  qtimeMax?: number | null;
  reworkLimit?: number | null;
  holdPoint?: boolean | null;
  holdReason?: string | null;
  batchMode?: string | null;
  batchSize?: number | null;
  inspectPlan?: string | null;
  samplingRate?: number | null;
  /** 12 寸预留（建列不启用）：光罩 / CP 测试程序 / 污染互斥组 / 监测片计划 / 腔体约束。 */
  reticleRef?: string | null;
  testProgram?: string | null;
  inhibitGroup?: string | null;
  npwPlan?: string | null;
  chamberSelect?: string | null;
  remark?: string | null;
  description?: string | null;
  /** 是否被路线步骤引用（禁删/禁禁用按钮判据）。 */
  referenced: boolean;
}


export interface OperationPayload {
  opCode?: string | null;
  opName: string;
  opType: 'PROCESS' | 'INSPECT' | 'REWORK';
  techCode?: string | null;
  recipeRef?: string | null;
  equipType?: string | null;
  capabilityCode?: string | null;
  edcPlanCode?: string | null;
  qtimeMin?: number | null;
  qtimeMax?: number | null;
  reworkLimit?: number | null;
  holdPoint?: boolean | null;
  holdReason?: string | null;
  batchMode?: string | null;
  batchSize?: number | null;
  inspectPlan?: string | null;
  samplingRate?: number | null;
  remark?: string | null;
  description?: string | null;
}


export interface OperationVarParam {
  id: string;
  paramKey: string;
  defaultValue?: string | null;
  minValue?: string | null;
  maxValue?: string | null;
  /** NONE 不可覆盖 / LOT 批次级 / WAFER 单片级 / SLOT 槽位级。 */
  overrideLevel: string;
  sortNo?: number | null;
}


export interface OperationVarParamPayload {
  paramKey: string;
  defaultValue?: string | null;
  minValue?: string | null;
  maxValue?: string | null;
  overrideLevel?: string | null;
  sortNo?: number | null;
}


export interface RecipeResolveOverride {
  paramKey: string;
  value: string;
}


export interface RecipeResolveRequest {
  productCode?: string | null;
  flowId: string;
  nodeId: string;
  equipmentCode: string;
  overrides?: RecipeResolveOverride[] | null;
}


export interface RecipeResolveVarValue {
  paramKey: string;
  value: string;
  source: string;
  minValue?: string | null;
  maxValue?: string | null;
  overrideLevel: string;
}


export interface RecipeResolveView {
  resolved: boolean;
  reason?: string | null;
  reasonDetail?: string | null;
  productCode?: string | null;
  flowId: string;
  flowCode?: string | null;
  familyCode?: string | null;
  flowVersionNo?: number | null;
  flowStatus?: string | null;
  nodeId: string;
  stepCode?: string | null;
  operationCode?: string | null;
  logicalRecipeRef?: string | null;
  logicalSource?: string | null;
  equipmentCode: string;
  assignRowId?: string | null;
  assignScope?: string | null;
  assignPriority?: number | null;
  recipeRule?: string | null;
  ppid?: string | null;
  ppidSource?: string | null;
  chamberCode?: string | null;
  rmsVersionNo?: number | null;
  rmsVersionStatus?: string | null;
  bodyHash?: string | null;
  variableParams?: RecipeResolveVarValue[] | null;
  resolvedAt?: string | null;
}




export type FlowStatus = 'UNFROZEN' | 'FROZEN' | 'ACTIVE' | 'DISABLED';


export interface FlowView {
  id: string;
  flowCode: string;
  flowName: string;
  techCode?: string | null;
  status: FlowStatus;
  flowXml?: string | null;
  remark?: string | null;
  description?: string | null;
  /** 流程种类：MAIN 主流程 / SUB 子流程（仅分类筛选，均可被 SUBFLOW 节点引用）。 */
  flowKind: 'MAIN' | 'SUB';
  stepCount: number;
  /** 版本族（同一套 Flow）；新建 = 自成族。 */
  familyCode?: string | null;
  /** 族内版本号（1..n）。 */
  versionNo?: number | null;
  // ---- V22 ICM：生效闸 / 分组轴 / 标注 / 编辑锁 ----
  /** 参数校验态（activate 硬前置）。 */
  validateState?: 'NOT_VALID' | 'VALID' | 'INVALID' | null;
  /** 校验摘要（如「1 ERROR / 2 WARN」）。 */
  validateMsg?: string | null;
  validateTime?: string | null;
  /** 站点分组轴（P2 填数据）。 */
  stageCode?: string | null;
  /** 返工流程标注（空 = 正常流程）。 */
  reworkOfFamily?: string | null;
  /** 返工流程整体计数上限（V23；reworkOfFamily 非空时生效）。 */
  reworkCountLimit?: number | null;
  /** 返工规格继承口径（V42 评审 P2）：INHERIT 沿用原流程 / OVERRIDE 自带规格。 */
  reworkSpecMode?: string | null;
  /** 编辑锁（人 vs 人；画布 XML 整份回传覆盖的并发保护）。 */
  isOccupied?: boolean | null;
  occupiedBy?: string | null;
}


export interface FlowStepView {
  id: string;
  nodeId: string;
  stepCode: string;
  stepName?: string | null;
  /** 步骤逻辑名（V43；MES 集成面稳定标识，可空 = 回退 stepCode）。 */
  logicalName?: string | null;
  stepType: string;
  stepNo: number;
  /** 引用工序编码（START/END/DECISION 为空）。 */
  operationCode?: string | null;
  recipeRef?: string | null;
  equipType?: string | null;
  /** 能力需求覆写（V21；可空 = 继承所引工序默认能力）。 */
  capabilityCode?: string | null;
  /** EDC Plan 引用码覆写（V21；可空 = 继承所引工序默认值）。 */
  edcPlanCode?: string | null;
  qtimeMin?: number | null;
  qtimeMax?: number | null;
  reworkLimit?: number | null;
  /** SUBFLOW 节点引用的目标流程编码。 */
  flowRef?: string | null;
  /** 批处理模式：SERIAL/PARALLEL/BATCH。 */
  batchMode?: string | null;
  batchSize?: number | null;
  /** Hold 点（关键站后暂停等释放）。 */
  holdPoint?: boolean | null;
  holdReason?: string | null;
  /** 检验计划引用（INSPECT，V14）。 */
  inspectPlan?: string | null;
  /** 抽样率（INSPECT，V14；百分比 0-100）。 */
  samplingRate?: number | null;
  // ---- V22 ICM 覆盖列（NULL = 继承工序默认） ----
  reticleRef?: string | null;
  contamLevel?: string | null;
  contamForbidden?: string | null;
  /** NPW 投片上限（片数，V23；可空 = 不限）。 */
  npwLimit?: number | null;
}


export interface FlowEdgeView {
  id: string;
  fromStepId: string;
  toStepId: string;
  edgeType: string;
  conditionExpr?: string | null;
}


export interface FlowQtimeView {
  id: string;
  fromNodeId: string;
  toNodeId: string;
  maxMinutes: number;
  action: 'HOLD' | 'SCRAP';
  /** 超限联动告警码（V23；可空 = 不告警）。 */
  alarmCode?: string | null;
  /** 预警提前量（V42；分钟；可空 = 不预警）。 */
  warnBeforeMin?: number | null;
  /** 设备组变体（V42；tool_group id；可空 = 流程默认）。 */
  toolGroupId?: string | null;
}


export interface FlowDetail {
  flow: FlowView;
  steps: FlowStepView[];
  edges: FlowEdgeView[];
  qtimes?: FlowQtimeView[];
}


export interface FlowEventView {
  id: string;
  flowId: string;
  flowCode: string;
  entityType: string;
  action: string;
  actor?: string | null;
  detail?: string | null;
  eventTime: string;
}


export interface FlowPayload {
  flowName: string;
  techCode?: string | null;
  remark?: string | null;
  description?: string | null;
  flowKind?: 'MAIN' | 'SUB' | null;
  /** 站点分组轴（拍板项 G，P2 填数据）。 */
  stageCode?: string | null;
  /** 返工流程标注（空 = 正常流程）。 */
  reworkOfFamily?: string | null;
  /** 返工流程整体计数上限（V23）。 */
  reworkCountLimit?: number | null;
  /** 返工规格继承口径（V42）：INHERIT/OVERRIDE。 */
  reworkSpecMode?: string | null;
}


export interface FlowCanvasPayload {
  xml: string;
}


export interface FlowValidationResult {
  valid: boolean;
  problems: string[];
}


export interface FlowRuleView {
  id: string;
  flowId: string;
  familyCode: string;
  versionNo: number;
  ruleCode: string;
  ruleName?: string | null;
  /** BEFORE_STEP_ENTER / AFTER_STEP_COMPLETE / BEFORE_DISPATCH。 */
  joinPoint: string;
  stepCode?: string | null;
  nodeId?: string | null;
  edgeType?: string | null;
  conditionExpr?: string | null;
  /** ALLOW / HOLD / SCRAP / ROUTE_OVERRIDE / INSERT_SEQUENCE。 */
  effect: string;
  effectParam?: string | null;
  priority: number;
  enabled: boolean;
  templateKey?: string | null;
}


export interface FlowRulePayload {
  ruleCode: string;
  ruleName?: string | null;
  joinPoint: string;
  stepCode?: string | null;
  nodeId?: string | null;
  edgeType?: string | null;
  conditionExpr?: string | null;
  effect: string;
  effectParam?: string | null;
  priority?: number | null;
  enabled?: boolean | null;
}


export interface FlowRuleEvaluatePayload {
  flowId: string;
  joinPoint: string;
  stepCode?: string | null;
  nodeId?: string | null;
  edgeType?: string | null;
  vars?: Record<string, string | number | boolean> | null;
}


export interface FlowRuleHit {
  ruleCode: string;
  ruleName?: string | null;
  effect: string;
  effectParam?: string | null;
  priority: number;
  conditionExpr?: string | null;
  unknownVars: string[];
}


export interface FlowRuleDecision {
  action: string;
  ruleCode?: string | null;
  param?: string | null;
}


export interface FlowRuleEvaluateResult {
  matched: FlowRuleHit[];
  decision: FlowRuleDecision;
}

