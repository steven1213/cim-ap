// 检验标准域领域类型（R4 域自注册；与后端 inspection 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

export interface InspectionStd {
  id: string;
  stdCode: string;
  stdName: string;
  productGroup: string | null;
  samplingType: string | null;
  aqlLevel: string | null;
  sampleQty: number | null;
  enabled: boolean;
  itemCount: number;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface InspectionStdPayload {
  stdCode: string;
  stdName: string;
  productGroup?: string | null;
  samplingType?: string | null;
  aqlLevel?: string | null;
  sampleQty?: number | null;
  enabled?: boolean;
}


export interface InspectionItem {
  id: string;
  itemCode: string;
  itemName: string;
  spec: string | null;
  method: string | null;
  instrument: string | null;
  defectLevel: string | null;
  sortNo: number;
}


export interface InspectionItemPayload {
  itemCode: string;
  itemName: string;
  spec?: string | null;
  method?: string | null;
  instrument?: string | null;
  defectLevel?: string | null;
  sortNo?: number;
}

