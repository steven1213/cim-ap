// 载具规格域领域类型（R4 域自注册；与后端 carrier 域 CarrierSpecAdminService.*View 对应，
// 经 src/types.ts 桶导出）。V45 域重写：规格层归 MDS，逐台实例归 MES（mes_carrier）。

// ---------------------------------------------------------------- 载具规格（V45）

export interface CarrierSpec {
  id: string;
  specCode: string;
  specName: string;
  carrierType: string | null;
  waferSize: string | null;
  capacity: number | null;
  /** 清洗上限（累计清洗次数寿命轴；null = 不限制） */
  cleanLimit: number | null;
  /** 单清洗周期绑定次数上限（清洗后复位；null = 不按次数触发） */
  useCountLimit: number | null;
  /** 单清洗周期累计使用时长上限（分钟；null = 不按时长触发） */
  usageTimeLimitMinutes: number | null;
  enabled: boolean;
  occupied: boolean;
  occupiedBy: string | null;
}

export interface CarrierSpecPayload {
  specName: string;
  carrierType?: string | null;
  waferSize?: string | null;
  capacity?: number | null;
  cleanLimit?: number | null;
  useCountLimit?: number | null;
  usageTimeLimitMinutes?: number | null;
  enabled?: boolean;
}
