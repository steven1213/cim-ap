// 载具域领域类型（R4 域自注册；与后端 carrier 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

// ---------------------------------------------------------------- 载具 / 光罩 / 检验标准 / 耗材（V31-V34）

export interface Carrier {
  id: string;
  carrierCode: string;
  carrierName: string;
  carrierType: string | null;
  waferSize: string | null;
  capacity: number | null;
  status: string | null;
  homeEquipmentId: string | null;
  homeEquipmentCode: string | null;
  currentLotId: string | null;
  waferQty: number | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface CarrierPayload {
  carrierCode: string;
  carrierName: string;
  carrierType?: string | null;
  waferSize?: string | null;
  capacity?: number | null;
  status?: string | null;
  homeEquipmentId?: string | null;
  currentLotId?: string | null;
  waferQty?: number | null;
  enabled?: boolean;
}

