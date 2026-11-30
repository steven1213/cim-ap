// 编码规则域领域类型（R4 域自注册；与后端 namingrule 域 AdminService.*View 对应，经 src/types.ts 桶导出）。

export interface NamingSegment {
  type: 'LITERAL' | 'ENUM' | 'DATE' | 'SEQ' | 'VAR';
  /** LITERAL: 常量文本。 */
  text?: string;
  /** ENUM: 上下文变量（须在对象 vars 白名单内）。 */
  var?: string;
  /** ENUM: 平台字典键（与 values 二选一）。 */
  dictKey?: string;
  /** ENUM: 自定义值列表。 */
  values?: string[];
  /** 段字符长度（SEQ=流水宽度必填 1-9；其余段可选，声明后校验等长——整码定长）。 */
  length?: number;
  /** DATE: 格式（yyyyMMdd / yyMMdd 等）。 */
  pattern?: string;
  /** SEQ: 起始值（缺省 1）。 */
  start?: number;
  /** SEQ: 分桶口径（含 BY_DATE 按天重置）。 */
  scope?: string;
}


export interface NamingRule {
  id: string;
  objectType: string;
  ruleName: string;
  segments: NamingSegment[];
  enabled: boolean;
  remark: string | null;
  description: string | null;
}


export interface NamingRuleObjectSpec {
  code: string;
  label: string;
  parentHint: string | null;
  vars: string[];
}


export interface NamingRulePayload {
  objectType?: string;
  ruleName?: string;
  segments?: NamingSegment[];
  enabled?: boolean;
  remark?: string | null;
  description?: string | null;
}


export interface NamingRulePreviewReq {
  objectType: string;
  segments: NamingSegment[];
  ctx?: Record<string, string>;
}


export interface NamingRulePreviewSegment {
  index: number;
  type: string;
  rendered: string;
  missing: boolean;
}


export interface NamingRulePreviewRes {
  example: string;
  regex: string;
  missingVars: string[];
  segmentResults: NamingRulePreviewSegment[];
}


export interface NamingCounterView {
  segmentIndex: number;
  scopeKey: string;
  currentValue: number;
}

