// 产品管理域领域类型（R4 域自注册；与后端 product 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

// ---------------------------------------------------------------- 产品管理域

export interface Technology {
  id: string;
  techCode: string;
  techName: string;
  techNode: string | null;
  remark: string | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface TechnologyPayload {
  techCode: string;
  techName: string;
  techNode?: string | null;
  remark?: string | null;
  enabled?: boolean;
}


export type ProductUsage = 'PRODUCTION' | 'ENGINEERING' | 'EXPERIMENT' | 'TEST' | 'NPW';


export type ProductNpwType = 'MONITOR' | 'DUMMY' | 'SEASON' | 'LITHO' | 'GENERIC';


export interface Product {
  id: string;
  productCode: string;
  productName: string;
  techCode: string | null;
  usageType: ProductUsage;
  npwType: ProductNpwType | null;
  productGroup: string | null;
  substrateType: string | null;
  waferSize: string | null;
  dieSizeX: number | null;
  dieSizeY: number | null;
  qtyUnitMode: string;
  pilotQty: number | null;
  pilotEveryN: number | null;
  owner: string | null;
  remark: string | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface ProductPayload {
  productCode: string;
  productName: string;
  techCode?: string | null;
  usageType?: ProductUsage;
  npwType?: ProductNpwType | null;
  productGroup?: string | null;
  substrateType?: string | null;
  waferSize?: string | null;
  dieSizeX?: number | null;
  dieSizeY?: number | null;
  qtyUnitMode?: string;
  pilotQty?: number | null;
  pilotEveryN?: number | null;
  owner?: string | null;
  remark?: string | null;
  enabled?: boolean;
}

