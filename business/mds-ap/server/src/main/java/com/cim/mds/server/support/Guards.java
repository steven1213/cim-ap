package com.cim.mds.server.support;

import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;
import org.springframework.util.StringUtils;

/**
 * 服务层通用文本守门——全站唯一实现（原来 30 个 AdminService 各抄一份私有副本）。
 *
 * <p>口径统一：{@link #requireText} 走 {@code mds.common.fieldRequired} 消息表键
 * （原来还有一批硬编码中文 {@code field + " 不能为空"} 的副本，属口径分裂，随本次
 * 收敛一并统一）；{@link #blankToNull}（不 trim）/ {@link #trimToNull}（trim）处理
 * 「选填字段空串入库存 null」。</p>
 */
public final class Guards {

    private Guards() {
    }

    /** 必填守门：空白即抛 400（PARAM_INVALID + fieldRequired 消息键，field 为字段名占位）。 */
    public static void requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.common.fieldRequired", field);
        }
    }

    /**
     * 必填 + 去空格：空白即抛 400（同 {@link #requireText}），非空白返回 {@code trim()} 结果。
     * 原 EdcAdminService.requireText / FlowRuleService.requireText 的共用口径。
     */
    public static String requireTrimmed(String value, String field) {
        requireText(value, field);
        return value.trim();
    }

    /** 选填文本：空白（不 trim）返回 null，否则原样。 */
    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /** 选填文本：空白返回 null，否则 trim。 */
    public static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
