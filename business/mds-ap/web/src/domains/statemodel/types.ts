// 状态模型域领域类型（R4 域自注册；与后端 statemodel 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

export interface StateModel {
  id: string;
  modelCode: string;
  modelName: string;
  dictCode: string;
  objectType: string;
  unitForm: string | null;
  states: string[];
}


export interface StateTransition {
  id: string;
  fromState: string;
  toState: string;
  triggerNote: string | null;
}


export interface StateTransitionPayload {
  fromState: string;
  toState: string;
  allowed: boolean;
  triggerNote?: string | null;
}


export interface StateModelPayload {
  modelCode?: string;
  modelName?: string;
  dictCode?: string;
  objectType?: string;
  unitForm?: string | null;
  stateCodes?: string[];
}

