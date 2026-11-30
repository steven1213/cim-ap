// 场地主数据域文案片段（R4 域自注册；由 lib/i18n/messages.ts glob 合并进内置包，键命名空间 mds.site.*）。
export const messages = {
  zh: {

  // ---------------- 厂区（Site） ----------------
  'mds.site.one': '厂区',
  'mds.site.createNew': '新建厂区',
  'mds.site.code': '厂区编码',
  'mds.site.name': '厂区名称',
  'mds.site.address': '地址',
  'mds.site.contactPerson': '负责人',
  'mds.site.contactPhone': '联系电话',
  'mds.site.fabCount': '晶圆厂数',

  // ---------------- 晶圆厂 ----------------
  'mds.fab.one': '晶圆厂',
  'mds.fab.createNew': '新建晶圆厂',
  'mds.fab.code': '晶圆厂编码',
  'mds.fab.name': '晶圆厂名称',
  'mds.fab.site': '所属厂区',
  'mds.fab.sitePlaceholder': '选择所属厂区',
  'mds.fab.type': '晶圆厂类型',
  'mds.fab.amhsType': 'AMHS 类型',
  'mds.fab.cleanGrade': '洁净等级',

  // ---------------- 区域 ----------------
  'mds.area.one': '区域',
  'mds.area.createNew': '新建区域',
  'mds.area.code': '区域编码',
  'mds.area.name': '区域名称',
  'mds.area.fab': '所属晶圆厂',
  'mds.area.fabPlaceholder': '选择所属晶圆厂',
  'mds.area.type': '工艺大类',

  // ---------------- 湾（Bay） ----------------
  'mds.bay.one': 'Bay',
  'mds.bay.createNew': '新建 Bay',
  'mds.bay.code': 'Bay 编码',
  'mds.bay.name': 'Bay 名称',
  'mds.bay.area': '所属区域',
  'mds.bay.areaPlaceholder': '选择所属区域',

  // ---------------- 机台位（Stage） ----------------
  'mds.stage.one': '机台位',
  'mds.stage.createNew': '新建机台位',
  'mds.stage.code': '机台位编码',
  'mds.stage.name': '机台位名称',
  'mds.stage.bay': '所属 Bay',
  'mds.stage.bayPlaceholder': '选择所属 Bay',

  // ---------------- 区域组（AreaGroup §9.1） ----------------
  'mds.group.one': '区域分组',
  'mds.group.memberCount': '成员区域',
  'mds.group.createNew': '新建区域分组',
  'mds.group.code': '分组编码',
  'mds.group.name': '分组名称',
  'mds.group.rename': '编辑区域分组',
  'mds.group.confirmDelete': '删除区域分组？组内区域会变为未分组。',
  'mds.group.filterAll': '全部区域分组',
  'mds.area.group': '所属区域分组',
  'mds.area.holdDept': 'Hold 默认处置部门',
  'mds.area.groupPlaceholder': '选择区域分组（可选）',
  'mds.loc.FAB': '晶圆厂',
  'mds.loc.AREA': '区域',
  'mds.loc.BAY': 'Bay',
  'mds.loc.STAGE': '机台位',
  'mds.topo.ungrouped': '未分组',

  // ---------------- 位置拓扑页 ----------------
  'mds.topo.empty': '暂无数据',
  'mds.topo.selectHint': '在左侧选择一个节点查看详情，或从树上发起新建',
  'mds.topo.disabled': '已停用',
  'mds.topo.enabled': '启用',
  'mds.topo.level': '层级',
  'mds.topo.status': '状态',
  'mds.topo.editLock': '编辑锁',
  'mds.topo.lockFree': '空闲',
  'mds.topo.lockedBy': '{{user}} 正在编辑',
  'mds.topo.lockedShort': '编辑中',
  'mds.topo.addChild': '新增{{child}}',
  },
  en: {

  // ---------------- sites ----------------
  'mds.site.one': 'Site',
  'mds.site.createNew': 'New site',
  'mds.site.code': 'Site code',
  'mds.site.name': 'Site name',
  'mds.site.address': 'Address',
  'mds.site.contactPerson': 'Owner',
  'mds.site.contactPhone': 'Phone',
  'mds.site.fabCount': 'Fabs',

  // ---------------- fabs ----------------
  'mds.fab.one': 'Fab',
  'mds.fab.createNew': 'New fab',
  'mds.fab.code': 'Fab code',
  'mds.fab.name': 'Fab name',
  'mds.fab.site': 'Site',
  'mds.fab.sitePlaceholder': 'Select a site',
  'mds.fab.type': 'Fab type',
  'mds.fab.amhsType': 'AMHS type',
  'mds.fab.cleanGrade': 'Clean grade',

  // ---------------- areas ----------------
  'mds.area.one': 'Area',
  'mds.area.createNew': 'New area',
  'mds.area.code': 'Area code',
  'mds.area.name': 'Area name',
  'mds.area.fab': 'Fab',
  'mds.area.fabPlaceholder': 'Select a fab',
  'mds.area.type': 'Process family',

  // ---------------- bays ----------------
  'mds.bay.one': 'Bay',
  'mds.bay.createNew': 'New bay',
  'mds.bay.code': 'Bay code',
  'mds.bay.name': 'Bay name',
  'mds.bay.area': 'Area',
  'mds.bay.areaPlaceholder': 'Select an area',

  // ---------------- stages ----------------
  'mds.stage.one': 'Stage',
  'mds.stage.createNew': 'New stage',
  'mds.stage.code': 'Stage code',
  'mds.stage.name': 'Stage name',
  'mds.stage.bay': 'Bay',
  'mds.stage.bayPlaceholder': 'Select a bay',

  // ---------------- area groups (AreaGroup §9.1) ----------------
  'mds.group.one': 'Area group',
  'mds.group.memberCount': 'Member areas',
  'mds.group.createNew': 'New area group',
  'mds.group.code': 'Group code',
  'mds.group.name': 'Group name',
  'mds.group.rename': 'Edit area group',
  'mds.group.confirmDelete': 'Delete this area group? Its areas become ungrouped.',
  'mds.group.filterAll': 'All area groups',
  'mds.area.group': 'Area group',
  'mds.area.holdDept': 'Default hold department',
  'mds.area.groupPlaceholder': 'Select a group (optional)',
  'mds.loc.FAB': 'Fab',
  'mds.loc.AREA': 'Area',
  'mds.loc.BAY': 'Bay',
  'mds.loc.STAGE': 'Stage',
  'mds.topo.ungrouped': 'Ungrouped',

  // ---------------- topology page ----------------
  'mds.topo.empty': 'No data yet',
  'mds.topo.selectHint': 'Select a node on the left, or create from the tree',
  'mds.topo.disabled': 'Disabled',
  'mds.topo.enabled': 'Enabled',
  'mds.topo.level': 'Level',
  'mds.topo.status': 'Status',
  'mds.topo.editLock': 'Edit lock',
  'mds.topo.lockFree': 'Free',
  'mds.topo.lockedBy': 'Being edited by {{user}}',
  'mds.topo.lockedShort': 'Editing',
  'mds.topo.addChild': 'Add {{child}}',
  },
};
