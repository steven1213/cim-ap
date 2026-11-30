// 原因码域领域类型（R4 域自注册；与后端 reason 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

export interface ReasonCodeTypeView {
  id: string;
  typeKey: string;
  typeName: string;
  sortNo: number;
  description?: string | null;
  codeCount: number;
}


export interface ReasonCodeTypePayload {
  typeKey: string;
  typeName: string;
  sortNo?: number | null;
  description?: string | null;
}


export interface ReasonCodeView {
  id: string;
  reasonCode: string;
  typeKey: string;
  shortName?: string | null;
  owningDept?: string | null;
  parentId?: string | null;
  parentCode?: string | null;
  nodePath: string;
  levelNo: number;
  enabled: boolean;
  sortNo: number;
  description?: string | null;
}


export interface ReasonCodeCreatePayload {
  reasonCode: string;
  typeKey: string;
  shortName?: string | null;
  owningDept?: string | null;
  parentId?: string | null;
  sortNo?: number | null;
  description?: string | null;
  enabled?: boolean | null;
}


export interface ReasonCodeUpdatePayload {
  shortName?: string | null;
  owningDept?: string | null;
  parentId?: string | null;
  sortNo?: number | null;
  description?: string | null;
  enabled?: boolean | null;
}

