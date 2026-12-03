// MES API 客户端。
// 传输层（Bearer、Result<T> 解包、401 清态、Accept-Language）在 @cim/data 的
// createHttpClient，与其余 ap 共用一份；本文件只保留 MES 自己的资源前缀与端点封装。
import { createHttpClient, type RequestOptions } from '@cim/data';
import { useAuthStore } from '@/store/authStore';
import type { RawMenuNode } from '@cim/shell';
import type { CarrierEventView, CarrierSpecView, CarrierView, EquipmentHistView, EquipmentProjectionView, ExecutionContextView, ExecutionHistView, ExecutionLotView, FlowGraphView, LotEventView, LotView, MeDto, NpwSourceView, OrderInboxView, ProductOrderView, ProjectionView, WorkOrderView } from '@/types';

export type { ApiError, RequestOptions } from '@cim/data';

/**
 * ⚠️ 与 store/authStore.ts 循环 import（它要 http 发 /me 与登出）。
 * 成立是因为 getToken / onUnauthorized 都是闭包，只在发请求时才求值。
 */
export const httpClient = createHttpClient({
  baseURL: '/api/v1',
  getToken: () => useAuthStore.getState().token,
  onUnauthorized: () => useAuthStore.getState().clear(),
  loginPath: '/login',
});

/** 启动探针：拉当前用户档案（裸 axios，401 返回 null 而非跳转）。 */
export function fetchMe(): Promise<MeDto | null> {
  return httpClient.fetchMe<MeDto>('/api/v1/mes/me');
}

/** 拉当前用户档案（已登录；走带拦截器实例，401 会清态跳登录）。 */
export function getMe(opts?: RequestOptions): Promise<MeDto | null> {
  return httpClient.get<MeDto | null>('/mes/me', undefined, opts);
}

/** 当前用户可见菜单树（后端按角色过滤；dev 通道为全量树）。 */
export function fetchMenus(): Promise<RawMenuNode[]> {
  return httpClient.get<RawMenuNode[]>('/mes/me/menus');
}

/** 查询执行态投影（派工热路径只读本库）。 */
export function listProjections(
  params: { domain: string; siteCode?: string; state?: string },
  opts?: RequestOptions,
): Promise<ProjectionView[]> {
  return httpClient.get<ProjectionView[]>('/mes/projections', params, opts);
}

// —— 生产订单：本地创建走 API；ERP 下发走防腐层 MQ 事件，两条路径共用领域服务 ——

export interface CreateProductOrderInput {
  orderName?: string;
  productCode: string;
  productVersion?: string;
  productDescription?: string;
  qtyOrdered: number;
  uom: string;
  priority?: number;
  dueAt?: string;
  plannedStartAt?: string;
  plannedEndAt?: string;
}

export function listProductOrders(opts?: RequestOptions): Promise<ProductOrderView[]> {
  return httpClient.get<ProductOrderView[]>('/mes/product-orders', undefined, opts);
}

export function createProductOrder(input: CreateProductOrderInput): Promise<ProductOrderView> {
  return httpClient.post<ProductOrderView>('/mes/product-orders', input);
}

/** 本地 DRAFT 编辑（后端仅允许 LOCAL + DRAFT）。 */
export function updateProductOrder(orderNo: string, input: CreateProductOrderInput): Promise<ProductOrderView> {
  return httpClient.put<ProductOrderView>(`/mes/product-orders/${encodeURIComponent(orderNo)}`, input);
}

/** 建单可选产品：MDS PRODUCT 域投影中启用的产品（本地 dev 由流水线种子提供）。 */
export interface AvailableProduct {
  productCode: string;
  productName: string;
}

export function listAvailableProducts(opts?: RequestOptions): Promise<AvailableProduct[]> {
  return httpClient.get<AvailableProduct[]>('/mes/available-products', undefined, opts);
}

export function confirmProductOrder(orderNo: string): Promise<ProductOrderView> {
  return httpClient.post<ProductOrderView>(`/mes/product-orders/${encodeURIComponent(orderNo)}/confirm`);
}

export function cancelProductOrder(orderNo: string, reason?: string): Promise<ProductOrderView> {
  return httpClient.post<ProductOrderView>(`/mes/product-orders/${encodeURIComponent(orderNo)}/cancel`, { reason });
}

// —— 工单 ——

export interface CreateWorkOrderInput {
  orderNo: string;
  flowCode: string;
  qtyPlanned: number;
  siteCode?: string;
  areaCode?: string;
  bayCode?: string;
  stageCode?: string;
  scheduledStart?: string;
  scheduledEnd?: string;
}

export function listWorkOrders(orderNo?: string, opts?: RequestOptions): Promise<WorkOrderView[]> {
  return httpClient.get<WorkOrderView[]>('/mes/work-orders', orderNo ? { orderNo } : undefined, opts);
}

export function createWorkOrder(input: CreateWorkOrderInput): Promise<WorkOrderView> {
  return httpClient.post<WorkOrderView>('/mes/work-orders', input);
}

export function releaseWorkOrder(workOrderNo: string): Promise<WorkOrderView> {
  return httpClient.post<WorkOrderView>(`/mes/work-orders/${encodeURIComponent(workOrderNo)}/release`);
}

export function completeWorkOrder(workOrderNo: string, qtyCompleted: number, qtyScrapped: number): Promise<WorkOrderView> {
  return httpClient.post<WorkOrderView>(`/mes/work-orders/${encodeURIComponent(workOrderNo)}/complete`,
    { qtyCompleted, qtyScrapped });
}

/** 撤销工单：后端同事务把占用数量退回生产订单。 */
export function cancelWorkOrder(workOrderNo: string): Promise<WorkOrderView> {
  return httpClient.post<WorkOrderView>(`/mes/work-orders/${encodeURIComponent(workOrderNo)}/cancel`);
}

// —— 批次（Lot）——

export interface CreateLotInput {
  workOrderNo: string;
  qty: number;
  uom?: string;
  lotType?: 'PRODUCTION' | 'ENGINEERING' | 'MONITOR' | 'DUMMY';
  carrierId?: string;
  slotCount?: number;
  scheduledStart?: string;
  scheduledEnd?: string;
  remark?: string;
}

export function listLots(workOrderNo?: string, opts?: RequestOptions): Promise<LotView[]> {
  return httpClient.get<LotView[]>('/mes/lots', workOrderNo ? { workOrderNo } : undefined, opts);
}

export function createLot(input: CreateLotInput): Promise<LotView> {
  return httpClient.post<LotView>('/mes/lots', input);
}

/** 批次发放：CREATED → RELEASED，占用数量不重复计账。 */
export function releaseLot(lotNo: string): Promise<LotView> {
  return httpClient.post<LotView>(`/mes/lots/${encodeURIComponent(lotNo)}/release`);
}

/** 批次作废：留 CANCELLED 轨迹并把占用数量退回工单。 */
export function cancelLot(lotNo: string, reason?: string): Promise<LotView> {
  return httpClient.post<LotView>(`/mes/lots/${encodeURIComponent(lotNo)}/cancel`, { reason });
}

/** 批次履历（追溯事实源）。 */
export function listLotEvents(lotNo: string, opts?: RequestOptions): Promise<LotEventView[]> {
  return httpClient.get<LotEventView[]>(`/mes/lots/${encodeURIComponent(lotNo)}/events`, undefined, opts);
}

// —— NPW 批次（非产品片：独立片源库存账，不挂工单、不回传 ERP）——

export interface CreateNpwLotInput {
  sourceLotNo: string;
  qty: number;
  npwType?: 'MONITOR' | 'FURNACE_MONITOR' | 'SEASON' | 'DUMMY' | 'SOURCE';
  triggerType?: 'MANUAL' | 'DAILY_MONITOR' | 'WITH_WAFER' | 'IDLE_SEASON' | 'RECIPE_CHANGE' | 'FILLER';
  requester?: string;
  purpose?: string;
  equipmentId?: string;
  chamberId?: string;
  recipeId?: string;
  recipeVersion?: string;
  carrierId?: string;
  slotCount?: number;
  remark?: string;
}

export function listNpwLots(opts?: RequestOptions): Promise<LotView[]> {
  return httpClient.get<LotView[]>('/mes/npw-lots', undefined, opts);
}

/** NPW 片源库存：建批时从中扣减可用片数，取消时归还。 */
export function listNpwSources(opts?: RequestOptions): Promise<NpwSourceView[]> {
  return httpClient.get<NpwSourceView[]>('/mes/npw-lots/sources', undefined, opts);
}

export function createNpwLot(input: CreateNpwLotInput): Promise<LotView> {
  return httpClient.post<LotView>('/mes/npw-lots', input);
}

/** NPW 批次发放：CREATED → RELEASED，进入 IN_USE。 */
export function releaseNpwLot(lotNo: string): Promise<LotView> {
  return httpClient.post<LotView>(`/mes/npw-lots/${encodeURIComponent(lotNo)}/release`);
}

/** NPW 批次作废：留 CANCELLED 轨迹并把数量归还片源。 */
export function cancelNpwLot(lotNo: string, reason?: string): Promise<LotView> {
  return httpClient.post<LotView>(`/mes/npw-lots/${encodeURIComponent(lotNo)}/cancel`, { reason });
}

export function listNpwLotEvents(lotNo: string, opts?: RequestOptions): Promise<LotEventView[]> {
  return httpClient.get<LotEventView[]>(`/mes/npw-lots/${encodeURIComponent(lotNo)}/events`, undefined, opts);
}

// —— ERP 集成待办 ——

export function listOrderInbox(opts?: RequestOptions): Promise<OrderInboxView[]> {
  return httpClient.get<OrderInboxView[]>('/mes/order-inbox', undefined, opts);
}

export function retryOrderInbox(caseNo: string): Promise<OrderInboxView> {
  return httpClient.post<OrderInboxView>(`/mes/order-inbox/${encodeURIComponent(caseNo)}/retry`);
}

export function discardOrderInbox(caseNo: string): Promise<OrderInboxView> {
  return httpClient.post<OrderInboxView>(`/mes/order-inbox/${encodeURIComponent(caseNo)}/discard`);
}

// —— 载具（实例层唯一权威；规格投影自 MDS 单向下发，只读） ——

export interface CarrierBatchCreateInput {
  specCode: string;
  quantity: number;
  prefix?: string;
}

export function listCarriers(
  params?: { specCode?: string; status?: string; keyword?: string },
  opts?: RequestOptions,
): Promise<CarrierView[]> {
  return httpClient.get<CarrierView[]>('/mes/carriers', params, opts);
}

export function batchCreateCarriers(input: CarrierBatchCreateInput, opts?: RequestOptions): Promise<CarrierView[]> {
  return httpClient.post<CarrierView[]>('/mes/carriers/batch', input, opts);
}

/** 绑定结果：rejectedReason 非空 = 阈值命中被拒（载具已置脏，置脏/告警随事务落库）。 */
export interface CarrierBindResult {
  view: CarrierView;
  rejectedReason: string | null;
}

export function bindCarrier(carrierNo: string, lotNo: string, opts?: RequestOptions): Promise<CarrierBindResult> {
  return httpClient.post<CarrierBindResult>(`/mes/carriers/${encodeURIComponent(carrierNo)}/bind`, { lotNo }, opts);
}

export function unbindCarrier(carrierNo: string, opts?: RequestOptions): Promise<CarrierView> {
  return httpClient.post<CarrierView>(`/mes/carriers/${encodeURIComponent(carrierNo)}/unbind`, undefined, opts);
}

export function cleanStartCarrier(carrierNo: string, opts?: RequestOptions): Promise<CarrierView> {
  return httpClient.post<CarrierView>(`/mes/carriers/${encodeURIComponent(carrierNo)}/clean-start`, undefined, opts);
}

export function cleanDoneCarrier(carrierNo: string, opts?: RequestOptions): Promise<CarrierView> {
  return httpClient.post<CarrierView>(`/mes/carriers/${encodeURIComponent(carrierNo)}/clean-done`, undefined, opts);
}

export function holdCarrier(carrierNo: string, reason?: string, opts?: RequestOptions): Promise<CarrierView> {
  return httpClient.post<CarrierView>(`/mes/carriers/${encodeURIComponent(carrierNo)}/hold`,
    reason ? { reason } : undefined, opts);
}

export function releaseCarrier(carrierNo: string, opts?: RequestOptions): Promise<CarrierView> {
  return httpClient.post<CarrierView>(`/mes/carriers/${encodeURIComponent(carrierNo)}/release`, undefined, opts);
}

export function scrapCarrier(carrierNo: string, reason: string, opts?: RequestOptions): Promise<CarrierView> {
  return httpClient.post<CarrierView>(`/mes/carriers/${encodeURIComponent(carrierNo)}/scrap`, { reason }, opts);
}

export function listCarrierEvents(carrierNo: string, opts?: RequestOptions): Promise<CarrierEventView[]> {
  return httpClient.get<CarrierEventView[]>(`/mes/carriers/${encodeURIComponent(carrierNo)}/events`, undefined, opts);
}

/** 载具规格投影（只读；state 过滤下推，批量创建选型传 ACTIVE）。 */
export function listCarrierSpecs(
  params?: { state?: string; keyword?: string },
  opts?: RequestOptions,
): Promise<CarrierSpecView[]> {
  return httpClient.get<CarrierSpecView[]>('/mes/carrier-specs', params, opts);
}

// ---------------------------------------------------------------- 路线执行（V8，路线执行设计 §6）

export function getExecutionContext(lotNo: string, opts?: RequestOptions): Promise<ExecutionContextView> {
  return httpClient.get<ExecutionContextView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/context`, undefined, opts);
}

export function listExecutionHist(lotNo: string, opts?: RequestOptions): Promise<ExecutionHistView[]> {
  return httpClient.get<ExecutionHistView[]>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/hist`, undefined, opts);
}

export function getFlowGraph(flowCode: string, version: number, opts?: RequestOptions): Promise<FlowGraphView> {
  return httpClient.get<FlowGraphView>('/mes/execution/flows', { flowCode, version }, opts);
}

export interface ExecutionTrackInInput {
  eqpId: string;
  chamberId?: string;
  recipeId?: string;
  recipeVersion?: string;
  paramJson?: string;
}

export interface ExecutionTrackOutInput {
  qtyGood?: number;
  qtyScrap?: number;
  scrapReason?: string;
  recipeId?: string;
  recipeVersion?: string;
  paramJson?: string;
}

export function moveInLot(lotNo: string, operationCode?: string, opts?: RequestOptions): Promise<ExecutionLotView> {
  return httpClient.post<ExecutionLotView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/move-in`,
    operationCode ? { operationCode } : undefined, opts);
}

export function trackInLot(lotNo: string, input: ExecutionTrackInInput, opts?: RequestOptions): Promise<ExecutionLotView> {
  return httpClient.post<ExecutionLotView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/track-in`, input, opts);
}

export function trackOutLot(lotNo: string, input: ExecutionTrackOutInput, opts?: RequestOptions): Promise<ExecutionLotView> {
  return httpClient.post<ExecutionLotView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/track-out`, input, opts);
}

export function moveOutLot(lotNo: string, opts?: RequestOptions): Promise<ExecutionLotView> {
  return httpClient.post<ExecutionLotView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/move-out`, undefined, opts);
}

export function completeLot(lotNo: string, opts?: RequestOptions): Promise<ExecutionLotView> {
  return httpClient.post<ExecutionLotView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/complete`, undefined, opts);
}

export function holdExecutionLot(lotNo: string, reason?: string, opts?: RequestOptions): Promise<ExecutionLotView> {
  return httpClient.post<ExecutionLotView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/hold`,
    reason ? { reason } : undefined, opts);
}

export function releaseExecutionLot(lotNo: string, opts?: RequestOptions): Promise<ExecutionLotView> {
  return httpClient.post<ExecutionLotView>(
    `/mes/execution/lots/${encodeURIComponent(lotNo)}/release`, undefined, opts);
}

// ---------------------------------------------------------------- 设备执行域（V9，设备执行域设计 §2.3）

export function listExecutionEquipments(opts?: RequestOptions): Promise<EquipmentProjectionView[]> {
  return httpClient.get<EquipmentProjectionView[]>('/mes/execution/equipments', undefined, opts);
}

export function listExecutionEquipmentHist(code: string, opts?: RequestOptions): Promise<EquipmentHistView[]> {
  return httpClient.get<EquipmentHistView[]>(
    `/mes/execution/equipments/${encodeURIComponent(code)}/hist`, undefined, opts);
}
