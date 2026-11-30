// 动态查询域领域类型（R4 域自注册；与后端 dynamicquery 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

// ============================================================ 动态查询/视图引擎（V39）

export interface QueryParamPayload {
  paramKey: string;
  paramLabel: string;
  paramType: 'STRING' | 'NUMBER' | 'DATE' | 'DICT';
  required?: boolean;
  dictCode?: string | null;
  sortNo?: number;
}


export interface QueryDef {
  id: string;
  queryCode: string;
  queryName: string;
  sqlText: string;
  pageSizeMax: number;
  enabled: boolean;
  validatedAt: string | null;
  params: Array<{
    id: string;
    paramKey: string;
    paramLabel: string;
    paramType: string;
    required: boolean;
    dictCode: string | null;
    sortNo: number;
  }>;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface QueryDefPayload {
  queryCode: string;
  queryName: string;
  sqlText: string;
  pageSizeMax?: number;
  enabled?: boolean;
  params: QueryParamPayload[];
}


export interface QueryColumnMeta {
  key: string;
  label: string;
  sqlType: string;
}


export interface ViewModelColPayload {
  colKey: string;
  colTitle?: string | null;
  titleKey?: string | null;
  width?: number | null;
  align?: 'LEFT' | 'CENTER' | 'RIGHT';
  visible?: boolean;
  formatType: 'NONE' | 'DATE' | 'DATETIME' | 'DICT' | 'NUMBER';
  formatArg?: string | null;
  sortNo?: number;
}


export interface ViewModel {
  id: string;
  viewCode: string;
  viewName: string;
  queryCode: string;
  queryName: string | null;
  permCode: string | null;
  allowExport: boolean;
  pageSize: number;
  enabled: boolean;
  cols: Array<{
    id: string;
    colKey: string;
    colTitle: string | null;
    titleKey: string | null;
    width: number | null;
    align: string;
    visible: boolean;
    formatType: string;
    formatArg: string | null;
    sortNo: number;
  }>;
  occupied: boolean;
  occupiedBy: string | null;
}


export interface ViewModelPayload {
  viewCode: string;
  viewName: string;
  queryCode: string;
  permCode?: string | null;
  allowExport?: boolean;
  pageSize?: number;
  enabled?: boolean;
  cols: ViewModelColPayload[];
}


export interface DynamicMeta {
  viewCode: string;
  viewName: string;
  queryCode: string;
  allowExport: boolean;
  pageSize: number;
  params: Array<{ key: string; label: string; type: string; required: boolean; dictCode: string | null }>;
  columns: Array<{ key: string; colTitle: string | null; titleKey: string | null; width: number | null; align: string; visible: boolean; formatType: string; formatArg: string | null }>;
}


export interface DynamicPageData {
  total: number;
  rows: Array<Record<string, unknown>>;
}

