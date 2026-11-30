package com.cim.mds.server.dynamicquery;

import com.cim.mds.server.meta.DictDef;
import com.cim.mds.server.meta.DictDef.ItemDef;
import com.cim.mds.server.meta.MdsDomainModule;
import com.cim.mds.server.meta.MdsRoles;
import com.cim.mds.server.meta.MenuDef;
import com.cim.mds.server.meta.PermDef;
import com.cim.mds.server.meta.TextDef;
import com.cim.mds.server.security.MdsPermissions;
import com.cim.system.menu.MenuType;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * 动态查询/视图引擎域模块（V39/V44）——本域全部接线（权限种子/角色授权/菜单/译文/
 * 业务文案/编辑锁/字典）的<b>单一事实源</b>。元数据驱动的列表配置，列调整零发版；
 * SQL 三层验证后落库，运行时只读+超时+封顶。
 */
@Component
public class DynamicQueryModule implements MdsDomainModule {

    @Override
    public String key() {
        return "dynamicquery";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.DQ_VIEW, "动态查询 查看"),
                new PermDef(MdsPermissions.DQ_CREATE, "动态查询 新建"),
                new PermDef(MdsPermissions.DQ_UPDATE, "动态查询 编辑（保存前三层验证）"),
                new PermDef(MdsPermissions.DQ_DELETE, "动态查询 删除"),
                new PermDef(MdsPermissions.VM_VIEW, "视图模型 查看"),
                new PermDef(MdsPermissions.VM_CREATE, "视图模型 新建"),
                new PermDef(MdsPermissions.VM_UPDATE, "视图模型 编辑（列配置硬校验）"),
                new PermDef(MdsPermissions.VM_DELETE, "视图模型 删除"),
                new PermDef(MdsPermissions.DYNAMIC_VIEW, "动态视图 运行时访问（视图未配 perm_code 时的兜底）"));
    }

    @Override
    public Map<String, List<String>> roleGrants() {
        return Map.of(
                MdsRoles.OPERATOR, List.of(
                        MdsPermissions.DQ_VIEW, MdsPermissions.DQ_CREATE, MdsPermissions.DQ_UPDATE,
                        MdsPermissions.DQ_DELETE,
                        MdsPermissions.VM_VIEW, MdsPermissions.VM_CREATE, MdsPermissions.VM_UPDATE,
                        MdsPermissions.VM_DELETE,
                        MdsPermissions.DYNAMIC_VIEW),
                MdsRoles.VIEWER, List.of(
                        MdsPermissions.DQ_VIEW, MdsPermissions.VM_VIEW, MdsPermissions.DYNAMIC_VIEW));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // —— 动态查询分组（本域独占，随模块走）——
        m.add(new MenuDef("grp.dq", null, MenuType.DIR, null, null, "mds.nav.group.dq", null, null, 38));
        m.add(new MenuDef("queryDefs", "grp.dq", MenuType.MENU, "/query-defs", "QueryDefPage",
                "mds.nav.queryDefs", "grid", MdsPermissions.DQ_VIEW, 10));
        m.add(new MenuDef("btn.queryDef.create", "queryDefs", MenuType.BUTTON, null, null,
                "mds.nav.queryDefs.action.create", null, MdsPermissions.DQ_CREATE, 10));
        m.add(new MenuDef("btn.queryDef.update", "queryDefs", MenuType.BUTTON, null, null,
                "mds.nav.queryDefs.action.update", null, MdsPermissions.DQ_UPDATE, 20));
        m.add(new MenuDef("btn.queryDef.delete", "queryDefs", MenuType.BUTTON, null, null,
                "mds.nav.queryDefs.action.delete", null, MdsPermissions.DQ_DELETE, 30));
        m.add(new MenuDef("viewModelList", "grp.dq", MenuType.MENU, "/view-models", "ViewModelPage",
                "mds.nav.viewModelList", "columns", MdsPermissions.VM_VIEW, 20));
        m.add(new MenuDef("btn.viewModel.create", "viewModelList", MenuType.BUTTON, null, null,
                "mds.nav.viewModelList.action.create", null, MdsPermissions.VM_CREATE, 10));
        m.add(new MenuDef("btn.viewModel.update", "viewModelList", MenuType.BUTTON, null, null,
                "mds.nav.viewModelList.action.update", null, MdsPermissions.VM_UPDATE, 20));
        m.add(new MenuDef("btn.viewModel.delete", "viewModelList", MenuType.BUTTON, null, null,
                "mds.nav.viewModelList.action.delete", null, MdsPermissions.VM_DELETE, 30));
        m.add(new MenuDef("dynamicViews", "grp.dq", MenuType.MENU, "/dynamic-views", "DynamicViewsPage",
                "mds.nav.dynamicViews", "monitor", MdsPermissions.DYNAMIC_VIEW, 30));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.group.dq", "动态查询", "Dynamic Queries"),
                new TextDef("mds.nav.queryDefs", "查询定义", "Query Definitions"),
                new TextDef("mds.nav.queryDefs.action.create", "查询·新建", "Query · create"),
                new TextDef("mds.nav.queryDefs.action.update", "查询·编辑", "Query · update"),
                new TextDef("mds.nav.queryDefs.action.delete", "查询·删除", "Query · delete"),
                new TextDef("mds.nav.viewModelList", "视图模型", "View Models"),
                new TextDef("mds.nav.viewModelList.action.create", "视图·新建", "View model · create"),
                new TextDef("mds.nav.viewModelList.action.update", "视图·编辑", "View model · update"),
                new TextDef("mds.nav.viewModelList.action.delete", "视图·删除", "View model · delete"),
                new TextDef("mds.nav.dynamicViews", "动态视图", "Dynamic Views"));
    }

    @Override
    public Map<String, String> bizMessagesZh() {
        return Map.ofEntries(
                Map.entry("mds.biz.dq.sqlEmpty", "SQL 文本不能为空"),
                Map.entry("mds.biz.dq.multiStatement", "只允许单条语句（检测到多余分号）"),
                Map.entry("mds.biz.dq.syntaxInvalid", "SQL 语法有误，请检查 SQL 文本"),
                Map.entry("mds.biz.dq.syntaxInvalidAt", "SQL 语法有误（约第 {0} 行，第 {1} 列），请检查 SQL 文本"),
                Map.entry("mds.biz.dq.notSelect", "只允许 SELECT 查询语句"),
                Map.entry("mds.biz.dq.intoForbidden", "不允许 SELECT ... INTO（写路径）"),
                Map.entry("mds.biz.dq.paramUndeclared", "SQL 引用了未声明的参数: {0}"),
                Map.entry("mds.biz.dq.paramUnused", "声明参数在 SQL 中未使用: {0}"),
                Map.entry("mds.biz.dq.dryRunFailed", "SQL 执行验证失败（表/列是否存在）: {0}"),
                Map.entry("mds.biz.dq.paramRequired", "必填参数缺失: {0}"),
                Map.entry("mds.biz.dq.paramTypeMismatch", "参数类型不匹配: {0}={1}（应为 {2}）"),
                Map.entry("mds.biz.dq.codeFormat", "编码格式非法（字母开头，仅字母/数字/-/_）: {0}"),
                Map.entry("mds.biz.dq.codeConflict", "编码已存在: {0}"),
                Map.entry("mds.biz.dq.fieldRequired", "{0} 不能为空"),
                Map.entry("mds.biz.dq.paramKeyFormat", "参数键格式非法（字母开头，仅字母/数字/_）: {0}"),
                Map.entry("mds.biz.dq.paramKeyConflict", "参数键重复: {0}"),
                Map.entry("mds.biz.dq.paramTypeInvalid", "参数类型非法: {0}（STRING/NUMBER/DATE/DICT）"),
                Map.entry("mds.biz.dq.paramDictRequired", "DICT 型参数必须带字典码: {0}"),
                Map.entry("mds.biz.dq.queryNotFound", "查询定义不存在: {0}"),
                Map.entry("mds.biz.dq.viewModelNotFound", "视图模型不存在: {0}"),
                Map.entry("mds.biz.dq.queryReferenced", "查询已被视图模型 {0} 引用，禁止删除"),
                Map.entry("mds.biz.dq.queryDisabled", "查询已停用: {0}"),
                Map.entry("mds.biz.dq.viewDisabled", "视图已停用: {0}"),
                Map.entry("mds.biz.dq.exportForbidden", "该视图未开放导出: {0}"),
                Map.entry("mds.biz.dq.colKeyInvalid", "列 {0} 不存在于查询 {1} 的结果集中"),
                Map.entry("mds.biz.dq.colKeyConflict", "列重复: {0}"),
                Map.entry("mds.biz.dq.colDictRequired", "DICT 格式化列必须带字典码: {0}"),
                Map.entry("mds.biz.dq.colDictNotFound", "列 {0} 的字典码不存在: {1}"),
                Map.entry("mds.biz.dq.alignInvalid", "对齐方式非法: {0}（LEFT/CENTER/RIGHT）"),
                Map.entry("mds.biz.dq.colsRequired", "视图至少需要一列"));
    }

    @Override
    public Map<String, String> bizMessagesEn() {
        return Map.ofEntries(
                Map.entry("mds.biz.dq.sqlEmpty", "SQL text must not be empty"),
                Map.entry("mds.biz.dq.multiStatement", "Only a single statement is allowed (extra semicolon detected)"),
                Map.entry("mds.biz.dq.syntaxInvalid", "Invalid SQL syntax. Please review the SQL text"),
                Map.entry("mds.biz.dq.syntaxInvalidAt", "Invalid SQL syntax near line {0}, column {1}. Please review the SQL text"),
                Map.entry("mds.biz.dq.notSelect", "Only SELECT statements are allowed"),
                Map.entry("mds.biz.dq.intoForbidden", "SELECT ... INTO is forbidden"),
                Map.entry("mds.biz.dq.paramUndeclared", "SQL references an undeclared parameter: {0}"),
                Map.entry("mds.biz.dq.paramUnused", "Declared parameter is not used in SQL: {0}"),
                Map.entry("mds.biz.dq.dryRunFailed", "SQL dry-run validation failed (table/column existence): {0}"),
                Map.entry("mds.biz.dq.paramRequired", "Required parameter missing: {0}"),
                Map.entry("mds.biz.dq.paramTypeMismatch", "Parameter type mismatch: {0}={1} (expected {2})"),
                Map.entry("mds.biz.dq.codeFormat", "Invalid code format (letter start; letters/digits/-/_ only): {0}"),
                Map.entry("mds.biz.dq.codeConflict", "Code already exists: {0}"),
                Map.entry("mds.biz.dq.fieldRequired", "{0} must not be empty"),
                Map.entry("mds.biz.dq.paramKeyFormat", "Invalid parameter key format: {0}"),
                Map.entry("mds.biz.dq.paramKeyConflict", "Duplicate parameter key: {0}"),
                Map.entry("mds.biz.dq.paramTypeInvalid", "Invalid parameter type: {0} (STRING/NUMBER/DATE/DICT)"),
                Map.entry("mds.biz.dq.paramDictRequired", "DICT parameter requires a dict code: {0}"),
                Map.entry("mds.biz.dq.queryNotFound", "Query definition not found: {0}"),
                Map.entry("mds.biz.dq.viewModelNotFound", "View model not found: {0}"),
                Map.entry("mds.biz.dq.queryReferenced", "Query is referenced by view model {0}, delete forbidden"),
                Map.entry("mds.biz.dq.queryDisabled", "Query is disabled: {0}"),
                Map.entry("mds.biz.dq.viewDisabled", "View model is disabled: {0}"),
                Map.entry("mds.biz.dq.exportForbidden", "Export is not allowed for this view: {0}"),
                Map.entry("mds.biz.dq.colKeyInvalid", "Column {0} does not exist in result set of query {1}"),
                Map.entry("mds.biz.dq.colKeyConflict", "Duplicate column: {0}"),
                Map.entry("mds.biz.dq.colDictRequired", "DICT formatted column requires a dict code: {0}"),
                Map.entry("mds.biz.dq.colDictNotFound", "Dict code of column {0} does not exist: {1}"),
                Map.entry("mds.biz.dq.alignInvalid", "Invalid alignment: {0} (LEFT/CENTER/RIGHT)"),
                Map.entry("mds.biz.dq.colsRequired", "At least one column is required"));
    }

    @Override
    public List<DictDef> dicts() {
        return List.of(
                // 动态查询/视图引擎（V39）
                new DictDef("mds.dq_param_type", "查询参数类型", List.of(
                        new ItemDef("STRING", "字符串", 10),
                        new ItemDef("NUMBER", "数字", 20),
                        new ItemDef("DATE", "日期", 30),
                        new ItemDef("DICT", "字典下拉", 40))),
                new DictDef("mds.dq_format_type", "列格式化类型", List.of(
                        new ItemDef("NONE", "原样", 10),
                        new ItemDef("DATE", "日期", 20),
                        new ItemDef("DATETIME", "日期时间", 30),
                        new ItemDef("DICT", "字典翻译", 40),
                        new ItemDef("NUMBER", "数字", 50))));
    }

    @Override
    public Map<String, String> editLockTables() {
        return Map.ofEntries(
                Map.entry("queryDef", "cim_query_def"),
                Map.entry("viewModel", "cim_view_model"));
    }

    @Override
    public Map<String, String> editLockUpdatePerms() {
        return Map.ofEntries(
                Map.entry("queryDef", MdsPermissions.DQ_UPDATE),
                Map.entry("viewModel", MdsPermissions.VM_UPDATE));
    }
}
