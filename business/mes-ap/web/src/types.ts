// 与 MES 后端 DTO 对齐的前端类型（字段名须与 server 完全一致）。

/** MES 当前用户档案（MesMeController.MeDto）。 */
export interface MeDto {
  userId: string | null;
  username: string | null;
  tenantId: string | null;
  roles: string[];
  permissions: string[];
  /** 后端是否启用 JWT 认证；false = dev 演示通道。 */
  authEnabled: boolean;
}

/** MES 执行态投影行（MesMdProjection）。 */
export interface ProjectionView {
  id: string;
  releaseId: string;
  entityId: string;
  entityCode: string | null;
  domain: string;
  siteCode: string | null;
  state: string | null;
  name: string | null;
  mdsVersion: number;
  payloadRef: string | null;
  syncedAt: string | null;
}

/** 生产订单（本地创建与 ERP 下发共用同一模型）。 */
export interface ProductOrderView {
  id: string;
  orderNo: string;
  orderName: string | null;
  source: 'LOCAL' | 'ERP';
  externalSystem: string | null;
  externalOrderNo: string | null;
  externalLineNo: string | null;
  externalVersion: number | null;
  productCode: string;
  productVersion: string | null;
  productDescription: string | null;
  qtyOrdered: number;
  uom: string;
  priority: number | null;
  dueAt: string | null;
  plannedStartAt: string | null;
  plannedEndAt: string | null;
  status: string;
  qtyAssigned: number;
  qtyCompleted: number;
  qtyScrapped: number;
  confirmedAt: string | null;
  closedAt: string | null;
}

/** 工单（P0 人工建单 / 发工 / 完工）。 */
export interface WorkOrderView {
  id: string;
  workOrderNo: string;
  productOrderId: string;
  flowCode: string;
  flowVersion: number | null;
  siteCode: string | null;
  qtyPlanned: number;
  qtyReleased: number;
  qtyCompleted: number;
  qtyScrapped: number;
  status: string;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  releasedAt: string | null;
  completedAt: string | null;
}

/** 批次（Lot）——单表 lot_class 分流：PRODUCT 挂工单，NPW 挂片源批次。 */
export interface LotView {
  id: string;
  lotNo: string;
  lotClass: 'PRODUCT' | 'ENGINEERING' | 'NPW';
  lotType: string;
  workOrderId: string | null;
  workOrderNo: string | null;
  productOrderNo: string | null;
  productCode: string | null;
  productVersion: string | null;
  flowCode: string | null;
  qty: number;
  uom: string;
  qtyCompleted: number;
  qtyScrapped: number;
  carrierId: string | null;
  slotCount: number | null;
  status: string;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  releasedAt: string | null;
  cancelledAt: string | null;
  remark: string | null;
  // NPW 专属（PRODUCT 批次为 null）
  npwType: string | null;
  sourceLotNo: string | null;
  npwStage: string | null;
  triggerType: string | null;
  requester: string | null;
  purpose: string | null;
  equipmentId: string | null;
  chamberId: string | null;
  recipeId: string | null;
  recipeVersion: string | null;
  qtyAvailable: number | null;
  inUseAt: string | null;
}

/** NPW 片源批次库存账（建批扣减 / 取消归还）。 */
export interface NpwSourceView {
  id: string;
  sourceLotNo: string;
  npwType: string;
  waferGrade: string | null;
  qtyTotal: number;
  qtyAvailable: number;
  uom: string;
  bank: string;
  carrierId: string | null;
  slotCount: number | null;
  status: string;
  remark: string | null;
}

/** 批次履历（只追加，不更新不删除）。 */
export interface LotEventView {
  id: string;
  eventNo: string;
  lotNo: string;
  eventType: string;
  fromStatus: string | null;
  toStatus: string | null;
  qtyDelta: number;
  reasonCode: string | null;
  occurredAt: string;
}

/** ERP 集成待办（翻译失败 / 业务冲突）。 */
export interface OrderInboxView {
  id: string;
  caseNo: string;
  sourceSystem: string;
  externalOrderNo: string;
  externalLineNo: string;
  externalVersion: number;
  eventId: string | null;
  errorCode: string | null;
  errorMessage: string | null;
  status: 'PENDING' | 'RESOLVED' | 'DISCARDED';
  retryCount: number;
  resolvedBy: string | null;
  resolvedAt: string | null;
}

// ---------- 数据字典（平台 sys_dict，DictPage 用） ----------

export interface DictInfo {
  id: string;
  code: string;
  name: string | null;
  status: 'ENABLED' | 'DISABLED';
  isSystem: boolean;
  description: string | null;
}

export interface DictItem {
  id: string;
  dictId: string;
  itemKey: string;
  i18nCode: string | null;
  itemValue: string | null;
  sortNo: number | null;
  status: 'ENABLED' | 'DISABLED';
  isSystem: boolean;
}

export interface DictPayload {
  code: string;
  name?: string | null;
  isSystem?: boolean;
  status?: 'ENABLED' | 'DISABLED';
  description?: string | null;
}

export interface DictItemPayload {
  itemKey: string;
  itemValue?: string | null;
  i18nCode?: string | null;
  sortNo?: number | null;
  status?: 'ENABLED' | 'DISABLED';
  isSystem?: boolean;
}

/** 载具实例（mes_carrier；规格属性实时并自投影 mes_carrier_spec）。 */
export interface CarrierView {
  id: string;
  carrierNo: string;
  specCode: string;
  specName: string | null;
  carrierType: string | null;
  waferSize: string | null;
  capacity: number | null;
  status: string;
  cleanCount: number;
  useCount: number;
  usageMinutes: number;
  currentLotNo: string | null;
  holdReason: string | null;
  scrappedReason: string | null;
  lastCleanedAt: string | null;
  firstUseAt: string | null;
}

/** 载具履历（只追加）。 */
export interface CarrierEventView {
  id: string;
  carrierNo: string;
  eventType: string;
  lotNo: string | null;
  beforeStatus: string | null;
  afterStatus: string | null;
  detail: string | null;
  occurredAt: string | null;
}

/** 载具规格投影（MDS 下发只读视图）。 */
export interface CarrierSpecView {
  id: string;
  specCode: string;
  specName: string | null;
  carrierType: string | null;
  waferSize: string | null;
  capacity: number | null;
  cleanLimit: number | null;
  useCountLimit: number | null;
  usageTimeLimitMinutes: number | null;
  state: string | null;
  mdsVersion: number;
  syncedAt: string | null;
}

// ---------------------------------------------------------------- 路线执行（V8）

/** 批次执行视图（执行上下文内嵌的 Lot 摘要）。 */
export interface ExecutionLotView {
  lotNo: string;
  status: string | null;
  stepState: string | null;
  flowCode: string | null;
  flowVersion: number | null;
  currentOperationCode: string | null;
  carrierId: string | null;
  qty: number | null;
  qtyCompleted: number | null;
  qtyScrapped: number | null;
  holdReason: string | null;
  trackInEqpId: string | null;
  trackInChamberId: string | null;
  trackInAt: string | null;
}

/** Flow 图节点投影（执行视角）。 */
export interface ExecutionStepView {
  stepNo: number | null;
  stepId: string;
  stepType: string;
  stepCode: string | null;
  stepName: string | null;
  operationCode: string | null;
  recipeRef: string | null;
  equipType: string | null;
  holdPoint: boolean | null;
}

/** 执行上下文（当前步 + 下一站预览 PFI）。 */
export interface ExecutionContextView {
  lot: ExecutionLotView;
  current: ExecutionStepView | null;
  next: ExecutionStepView | null;
  atEnd: boolean;
}

/** Move 事务链履历行（五要素）。 */
export interface ExecutionHistView {
  lotNo: string;
  stepNo: number | null;
  operationCode: string | null;
  stepName: string | null;
  eventType: string;
  eqpId: string | null;
  chamberId: string | null;
  recipeId: string | null;
  userId: string | null;
  paramJson: string | null;
  qtyGood: number | null;
  qtyScrap: number | null;
  scrapReason: string | null;
  occurredAt: string | null;
}

/** Flow 图投影（整图）。 */
export interface FlowGraphView {
  flowCode: string | null;
  flowVersion: number | null;
  steps: Array<ExecutionStepView & { flowState: string | null }>;
  edges: Array<{ fromStepId: string; toStepId: string; edgeType: string; conditionExpr: string | null }>;
}

/** 设备投影（执行视角；设备执行域设计 §4.1）。 */
export interface EquipmentProjectionView {
  equipmentCode: string;
  equipmentName: string;
  classCode: string | null;
  waferSizes: string | null;
  batchMin: number | null;
  batchMax: number | null;
  stateCode: string;
  state: string | null;
  mdsVersion: number | null;
}

/** 设备状态履历行。 */
export interface EquipmentHistView {
  equipmentCode: string;
  fromState: string;
  toState: string;
  reasonCode: string | null;
  remark: string | null;
  source: string;
  occurredAt: string | null;
}
