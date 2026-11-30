// 光罩域领域类型（R4 域自注册；与后端 reticle 域 AdminService.*View 对应，经 src/types.ts 桶导出）。


export interface Reticle {
  id: string;
  reticleCode: string;
  reticleName: string;
  layer: string | null;
  waferSize: string | null;
  plateSize: string | null;
  techCode: string | null;
  status: string | null;
  homeEquipmentId: string | null;
  homeEquipmentCode: string | null;
  shelf: string | null;
  slot: string | null;
  usageCount: number;
  usageLimit: number | null;
  expiryDate: string | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface ReticlePayload {
  reticleCode: string;
  reticleName: string;
  layer?: string | null;
  waferSize?: string | null;
  plateSize?: string | null;
  techCode?: string | null;
  status?: string | null;
  homeEquipmentId?: string | null;
  shelf?: string | null;
  slot?: string | null;
  usageCount?: number;
  usageLimit?: number | null;
  expiryDate?: string | null;
  enabled?: boolean;
}

