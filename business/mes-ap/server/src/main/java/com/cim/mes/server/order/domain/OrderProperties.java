package com.cim.mes.server.order.domain;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * MES 订单配置（{@code cim.mes.orders.*}）。
 *
 * <p>autoConfirm 已确认默认 true：ERP 下发翻译校验通过即 CONFIRMED，
 * 失败/冲突进 inbox，不人工逐单确认。</p>
 */
@Component
@ConfigurationProperties(prefix = "cim.mes.orders")
public class OrderProperties {

    /** ERP 下发是否自动确认。 */
    private boolean autoConfirm = true;

    /** 原始报文引用前缀（只存引用，不存报文全文）。 */
    private String payloadRefPrefix = "mes://order-inbox";

    public boolean isAutoConfirm() {
        return autoConfirm;
    }

    public void setAutoConfirm(boolean autoConfirm) {
        this.autoConfirm = autoConfirm;
    }

    public String getPayloadRefPrefix() {
        return payloadRefPrefix;
    }

    public void setPayloadRefPrefix(String payloadRefPrefix) {
        this.payloadRefPrefix = payloadRefPrefix;
    }
}
