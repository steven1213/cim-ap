package com.cim.mes.server.order.interfaces.erp;

/**
 * 永久性的翻译错误（未知枚举 / 缺必填 / 映射缺失）。
 *
 * <p>这类错误重试多少次都不会成功：监听器捕获后写 inbox，不交 MQ 重试。
 * 瞬时故障（DB / broker）仍抛出交框架重试，不在这里吞。</p>
 */
public class ErpTranslationException extends RuntimeException {

    private final String code;

    public ErpTranslationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
