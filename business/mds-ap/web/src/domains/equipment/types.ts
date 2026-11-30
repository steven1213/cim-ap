// 设备域域领域类型（R4 域自注册；与后端 equipment 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

// ---------------------------------------------------------------- 设备域

export type EqKind =
  | 'PROCESS'
  | 'METRO'
  | 'TEST'
  | 'ASSY'
  | 'MATERIAL'
  | 'FACILITY'
  | 'TOOL'


export interface EquipmentClass {
  id: string;
  classCode: string;
  className: string;
  kindCode: EqKind;
  equipClassCode: string | null;
  defaultWaferSizes: string | null;
  defaultCarrierTypes: string | null;
  defaultBatchMin: number | null;
  defaultBatchMax: number | null;
  defaultStandardWph: number | null;
  remark: string | null;
  enabled: boolean;
  description: string | null;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface EquipmentClassPayload {
  classCode: string;
  className: string;
  kindCode: EqKind;
  equipClassCode?: string | null;
  defaultWaferSizes?: string | null;
  defaultCarrierTypes?: string | null;
  defaultBatchMin?: number | null;
  defaultBatchMax?: number | null;
  defaultStandardWph?: number | null;
  remark?: string | null;
  enabled?: boolean;
  description?: string | null;
}


export interface ToolGroup {
  id: string;
  groupCode: string;
  groupName: string;
  classCode: string;
  className: string | null;
  members: ToolGroupMemberItem[];
  remark: string | null;
  enabled: boolean;
  description: string | null;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface ToolGroupMemberItem {
  equipmentCode: string;
  priority: number | null;
}


export interface ToolGroupPayload {
  groupCode: string;
  groupName: string;
  classCode: string;
  remark?: string | null;
  enabled?: boolean;
  description?: string | null;
}


export interface EquipmentCapabilityItem {
  capabilityCode: string;
  waferSize: string | null;
}


export interface Equipment {
  id: string;
  equipmentCode: string;
  equipmentName: string;
  classCode: string;
  className: string | null;
  kindCode: string | null;
  locationType: 'FAB' | 'AREA' | 'BAY' | 'STAGE';
  locationId: string;
  ownerUser: string | null;
  owningDept: string | null;
  controlMode: string | null;
  productionMode: string;
  vendor: string | null;
  modelNo: string | null;
  serialNo: string | null;
  assetNo: string | null;
  installDate: string | null;
  waferSizes: string | null;
  carrierTypes: string | null;
  batchMin: number | null;
  batchMax: number | null;
  standardWph: number | null;
  stateCode: string | null;
  remark: string | null;
  enabled: boolean;
  description: string | null;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface EquipmentPayload {
  equipmentCode: string;
  equipmentName: string;
  classCode: string;
  locationType: 'FAB' | 'AREA' | 'BAY' | 'STAGE';
  locationId: string;
  ownerUser?: string | null;
  owningDept?: string | null;
  controlMode?: string | null;
  productionMode?: string | null;
  vendor?: string | null;
  modelNo?: string | null;
  serialNo?: string | null;
  assetNo?: string | null;
  installDate?: string | null;
  waferSizes?: string | null;
  carrierTypes?: string | null;
  batchMin?: number | null;
  batchMax?: number | null;
  standardWph?: number | null;
  stateCode?: string | null;
  remark?: string | null;
  enabled?: boolean;
  description?: string | null;
}


export interface EquipmentUnit {
  id: string;
  equipmentId: string;
  unitCode: string;
  unitName: string;
  unitClass: 'MODULE' | 'SUBSYSTEM';
  unitType: string;
  stateCode: string | null;
  portNo: number | null;
  capacity: number | null;
  carrierCategory: string | null;
  loadPurpose: string | null;
  contaminationLevel: string | null;
  enabled: boolean;
  description: string | null;
}


export interface EquipmentUnitPayload {
  unitCode: string;
  unitName: string;
  unitClass: 'MODULE' | 'SUBSYSTEM';
  unitType: string;
  stateCode?: string | null;
  portNo?: number | null;
  capacity?: number | null;
  carrierCategory?: string | null;
  loadPurpose?: string | null;
  contaminationLevel?: string | null;
  enabled?: boolean;
  description?: string | null;
}


export interface StockerBank {
  id: string;
  equipmentId: string;
  equipmentCode: string | null;
  equipmentName: string | null;
  bankCode: string;
  bankName: string;
  bankType: string | null;
  capacity: number | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface StockerBankPayload {
  equipmentId: string;
  bankCode: string;
  bankName: string;
  bankType?: string | null;
  capacity?: number | null;
  enabled?: boolean;
}


export interface BankTransferRule {
  id: string;
  fromBankId: string;
  toBankId: string;
  priority: number | null;
  enabled: boolean;
}


export interface BankTransferRulePayload {
  fromBankId: string;
  toBankId: string;
  priority?: number | null;
  enabled?: boolean;
}


export interface Capability {
  id: string;
  capabilityCode: string;
  capabilityName: string;
  remark: string | null;
  enabled: boolean;
  description: string | null;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface CapabilityPayload {
  capabilityCode: string;
  capabilityName: string;
  remark?: string | null;
  enabled?: boolean;
  description?: string | null;
}

