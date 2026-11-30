// 班组排班域领域类型（R4 域自注册；与后端 shift 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

// ============================================================ 班组排班（V17）

export interface ShiftView {
  id: string;
  shiftCode: string;
  shiftName: string;
  startTime: string;
  endTime: string;
  crossDay: boolean;
  color?: string | null;
  enabled: boolean;
  sortNo: number;
  description?: string | null;
}


export interface ShiftPayload {
  shiftCode: string;
  shiftName: string;
  startTime: string;
  endTime: string;
  crossDay: boolean;
  color?: string | null;
  enabled: boolean;
  sortNo: number;
  description?: string | null;
}


export interface ShiftPatternView {
  id: string;
  patternCode: string;
  patternName: string;
  cycleDays: number;
  detail: string[];
  enabled: boolean;
  sortNo: number;
  description?: string | null;
}


export interface ShiftPatternPayload {
  patternCode: string;
  patternName: string;
  cycleDays: number;
  detail: string[];
  enabled: boolean;
  sortNo: number;
  description?: string | null;
}


export interface ShiftAssignmentView {
  id: string;
  workDate: string;
  userId: string;
  username: string;
  shiftCode: string;
  source: string;
  version: number;
}


export interface ShiftCellPayload {
  workDate: string;
  userId: string;
  username?: string;
  shiftCode?: string | null;
}


export interface ShiftGeneratePayload {
  patternCode: string;
  startDate: string;
  userIds: string[];
  usernames?: Record<string, string>;
}


export interface ShiftCopyPayload {
  fromWeekStart: string;
  toWeekStart: string;
}


export interface ShiftUserOption {
  userId: string;
  username: string;
  enabled: boolean;
}


export interface ShiftLogView {
  id: string;
  workDate: string;
  shiftCode: string;
  shiftName: string;
  handoverUser: string;
  handoverName?: string | null;
  receiverUser?: string | null;
  receiverName?: string | null;
  equipmentIssue?: string | null;
  pendingItems?: string | null;
  remarks?: string | null;
  acked: boolean;
  ackBy?: string | null;
  ackName?: string | null;
  ackAt?: string | null;
  version: number;
}


export interface ShiftLogPayload {
  id?: string | null;
  workDate?: string | null;
  shiftCode: string;
  receiverUser?: string | null;
  receiverName?: string | null;
  equipmentIssue?: string | null;
  pendingItems?: string | null;
  remarks?: string | null;
}


export interface ControlSwitchView {
  id: string;
  controlCode: string;
  domainCode: string;
  name: string;
  enabled: boolean;
  description?: string | null;
}


export interface ShiftSwapView {
  id: string;
  swapType: 'SWAP' | 'SUBSTITUTE';
  status: 'PENDING' | 'TARGET_CONFIRMED' | 'APPROVING' | 'APPLIED' | 'REJECTED' | 'CANCELLED';
  initiatorId: string;
  initiatorName?: string | null;
  targetId: string;
  targetName?: string | null;
  initiatorWorkDate: string;
  initiatorShiftCode: string;
  targetWorkDate?: string | null;
  targetShiftCode?: string | null;
  reason?: string | null;
  targetConfirmName?: string | null;
  targetConfirmAt?: string | null;
  rejectReason?: string | null;
  appliedAt?: string | null;
  version: number;
}


export interface ShiftSwapPayload {
  swapType: 'SWAP' | 'SUBSTITUTE';
  targetId: string;
  targetName?: string;
  myWorkDate: string;
  myShiftCode: string;
  targetWorkDate?: string | null;
  targetShiftCode?: string | null;
  reason?: string;
}

