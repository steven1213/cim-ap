// 载具规格域文案片段（R4 域自注册；由 lib/i18n/messages.ts glob 合并进内置包，键命名空间 mds.carrier.*）。
export const messages = {
  zh: {
  // —— 载具规格（V45：规格层主数据；实例层归 MES）——
  'mds.carrier.code': '规格编码',
  'mds.carrier.specCodeHint': '参与 MES 载具号生成（{前缀}{规格码}-{流水}），全局唯一、建后不可改',
  'mds.carrier.name': '规格名称',
  'mds.carrier.type': '载具类型',
  'mds.carrier.waferSize': '适用晶圆尺寸',
  'mds.carrier.capacity': '额定槽数',
  'mds.carrier.cleanLimit': '清洗上限',
  'mds.carrier.cleanLimitHint': '累计清洗次数达到上限后，载具清洗完成将强制停用（HOLD）待评估；留空 = 不限制',
  'mds.carrier.useCountLimit': '绑定次数上限',
  'mds.carrier.useCountLimitHint': '单清洗周期内绑定次数上限（清洗后复位）；与使用时长上限双重触发取先到；留空 = 不按次数触发',
  'mds.carrier.timeLimit': '使用时长上限（分钟）',
  'mds.carrier.timeLimitHint': '单清洗周期内累计使用时长上限（分钟，按绑定/解绑差值累加）；留空 = 不按时长触发',
  'mds.carrier.listTitle': '载具规格',
  'mds.carrier.createTitle': '新建载具规格',
  'mds.carrier.searchPlaceholder': '搜索规格编码、名称',
  },
  en: {
  // —— Carrier Specs (V45: spec master data in MDS; unit instances live in MES) ——
  'mds.carrier.code': 'Spec code',
  'mds.carrier.specCodeHint': 'Used in MES carrier number generation ({prefix}{spec}-{seq}); globally unique and immutable',
  'mds.carrier.name': 'Spec name',
  'mds.carrier.type': 'Carrier type',
  'mds.carrier.waferSize': 'Wafer size',
  'mds.carrier.capacity': 'Slots',
  'mds.carrier.cleanLimit': 'Clean limit',
  'mds.carrier.cleanLimitHint': 'When cumulative clean count reaches the limit, the carrier is forced to HOLD after cleaning for review; empty = unlimited',
  'mds.carrier.useCountLimit': 'Bind count limit',
  'mds.carrier.useCountLimitHint': 'Max bind count per cleaning cycle (reset on cleaning); whichever of count/time limit hits first triggers; empty = disabled',
  'mds.carrier.timeLimit': 'Usage time limit (min)',
  'mds.carrier.timeLimitHint': 'Max accumulated usage minutes per cleaning cycle (accrued on bind/unbind); empty = disabled',
  'mds.carrier.listTitle': 'Carrier Specs',
  'mds.carrier.createTitle': 'New carrier spec',
  'mds.carrier.searchPlaceholder': 'Search spec code, name',
  },
};
