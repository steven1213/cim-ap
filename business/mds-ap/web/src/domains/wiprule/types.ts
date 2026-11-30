// WIP 规则域领域类型（R4 域自注册；与后端 wiprule 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

export interface LotPriority {
  id: string;
  priorityCode: string;
  priorityName: string;
  score: number;
  defaultFlag: boolean;
  escalateAfterHours: number | null;
  escalateToCode: string | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface LotPriorityPayload {
  priorityCode?: string;
  priorityName: string;
  score: number;
  defaultFlag?: boolean;
  escalateAfterHours?: number | null;
  escalateToCode?: string | null;
  enabled?: boolean;
}


export interface HoldType {
  id: string;
  typeKey: string;
  typeName: string;
  scope: string;
  releaseRoles: string | null;
  requiresMrb: boolean;
  requiresOcapClosed: boolean;
  sortNo: number;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface HoldTypePayload {
  typeKey?: string;
  typeName: string;
  scope: string;
  releaseRoles?: string | null;
  requiresMrb?: boolean;
  requiresOcapClosed?: boolean;
  sortNo?: number;
  enabled?: boolean;
}


export interface BatchRule {
  id: string;
  ruleCode: string;
  productId: string;
  productCode: string | null;
  productName: string | null;
  alignMode: string;
  keepQtyBalance: boolean;
  tailendMinQty: number | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface BatchRulePayload {
  ruleCode?: string;
  productId: string;
  alignMode?: string;
  keepQtyBalance?: boolean;
  tailendMinQty?: number | null;
  enabled?: boolean;
}


export interface EquipQual {
  id: string;
  equipmentId: string;
  recipeRef: string | null;
  productId: string | null;
  qualState: string;
  effectiveFrom: string;
  effectiveTo: string;
  expireAction: string;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface EquipQualPayload {
  equipmentId: string;
  recipeRef?: string | null;
  productId?: string | null;
  qualState?: string;
  effectiveFrom: string;
  effectiveTo: string;
  expireAction?: string;
  enabled?: boolean;
}


export interface SamplingPlan {
  id: string;
  planCode: string;
  planName: string;
  level: string;
  frequencyType: string;
  frequencyValue: number | null;
  pickRule: string;
  pickValue: number | null;
  inspectionStdId: string | null;
  edcParamSetId: string | null;
  tightenOnFail: boolean;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface SamplingPlanPayload {
  planCode?: string;
  planName: string;
  level?: string;
  frequencyType?: string;
  frequencyValue?: number | null;
  pickRule?: string;
  pickValue?: number | null;
  inspectionStdId?: string | null;
  edcParamSetId?: string | null;
  tightenOnFail?: boolean;
  enabled?: boolean;
}


export interface MaterialAlias {
  id: string;
  consumableId: string;
  consCode: string | null;
  aliasType: string;
  aliasCode: string;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface MaterialAliasPayload {
  consumableId: string;
  aliasType: string;
  aliasCode: string;
}


export interface WaferMapTemplate {
  id: string;
  templateCode: string;
  templateName: string;
  waferSize: string | null;
  gridRows: number;
  gridCols: number;
  dieWidthUm: number | null;
  dieHeightUm: number | null;
  notchOrFlat: string | null;
  dieOrigin: string | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface WaferMapPayload {
  templateCode: string;
  templateName: string;
  waferSize?: string | null;
  gridRows: number;
  gridCols: number;
  dieWidthUm?: number | null;
  dieHeightUm?: number | null;
  notchOrFlat?: string | null;
  dieOrigin?: string | null;
  enabled?: boolean;
}

