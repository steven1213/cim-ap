package com.cim.mds.server.console;

import java.util.Map;

/**
 * MDS 业务错误文案种子（V22）——配合 {@code BizException.of(code, key, args)} 的业务级
 * i18n 键（{@code mds.biz.*}），由 {@link MdsConsoleSeedService} 启动时幂等写入库
 * （scope=SYSTEM，管理后台可在线维护，键缺失时兜底 BizCode 级默认文案）。
 *
 * <p>模板占位符用 {@code {0}}/{@code {1}}（MessageFormat 口径，{@code DbMessageResolver}
 * 按请求 Accept-Language 解析）。</p>
 *
 * <p><b>域模块（R1 SPI）</b>：业务域文案（operation/flow/assign/attr/paramDef/bind 及
 * 其余已迁移域）随各 {@code XxModule.bizMessagesZh/En} 走，不在本文件——
 * 本文件只剩平台级文案（通用 + 编辑锁）。编辑锁文案虽以 {@code mds.biz.editlock.*}
 * 命名，但为跨域共用基础设施（{@code EditLockSupport} 抛出），保留在平台级。</p>
 */
public final class MdsBizMessages {

    private MdsBizMessages() {}

    /** 简体中文。 */
    public static final Map<String, String> ZH = Map.ofEntries(
            // ---- 通用 ----
            Map.entry("mds.common.fieldRequired", "{0} 不能为空"),
            // ---- 编辑锁（跨域共用基础设施）----
            Map.entry("mds.biz.editlock.occupied", "该记录正在被 {0} 编辑，暂不能修改"),
            Map.entry("mds.biz.editlock.noPerm", "无操作权限: {0}"),
            Map.entry("mds.biz.editlock.unknownType", "未知位置层类型: {0}"));

    /** 英文（注意避开 MessageFormat 单引号转义陷阱，不使用撇号缩写）。 */
    public static final Map<String, String> EN = Map.ofEntries(
            // ---- common ----
            Map.entry("mds.common.fieldRequired", "{0} is required"),
            // ---- edit lock (shared infrastructure) ----
            Map.entry("mds.biz.editlock.occupied", "Record is being edited by {0}, try again later"),
            Map.entry("mds.biz.editlock.noPerm", "Access denied: {0}"),
            Map.entry("mds.biz.editlock.unknownType", "Unknown lock type: {0}"));
}
