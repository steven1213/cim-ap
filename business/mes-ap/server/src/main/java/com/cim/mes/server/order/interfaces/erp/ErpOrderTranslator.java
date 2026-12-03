package com.cim.mes.server.order.interfaces.erp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import com.cim.mes.server.order.domain.OrderSource;
import com.cim.mes.server.order.domain.ProductOrderCommand;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * ERP → MES 翻译器：防腐层的核心。
 *
 * <p><b>只做翻译、边界校验、编码映射</b>，不放业务规则或流程编排（Microsoft ACL 模式）：
 * 订单能不能改、数量怎么守恒、状态如何流转，全在 domain service。ERP 字段/枚举/时间格式
 * 到这里为止，输出是干净的 {@link ProductOrderCommand}。</p>
 */
@Component
@RequiredArgsConstructor
public class ErpOrderTranslator {

    private static final String ERR_MAPPING = "mes.biz.acl.mappingMissing";
    private static final String ERR_INVALID = "mes.biz.acl.invalidPayload";
    private static final int DEFAULT_PRIORITY = 5;

    private final ErpCodeMappingRepository mappingRepository;

    public ProductOrderCommand translate(ErpOrderMessage msg, String payloadRef) {
        String system = required(msg.externalSystem(), "externalSystem");
        String orderNo = required(msg.externalOrderNo(), "externalOrderNo");
        String lineNo = msg.externalLineNo() == null || msg.externalLineNo().isBlank()
                ? "1" : msg.externalLineNo();
        String plant = required(msg.plantExternalCode(), "plantExternalCode");
        String product = required(msg.productExternalCode(), "productExternalCode");

        // 站点映射只用于按站点选择 ACL 编码（Site 属于执行层，不写进生产订单）
        String siteCode = lookup(MappingType.PLANT, system, plant, null);
        String productCode = lookup(MappingType.MATERIAL, system, product, siteCode);
        String uom = lookup(MappingType.UOM, system, required(msg.uom(), "uom"), siteCode);
        Integer priority = priority(system, msg.priorityExternal(), siteCode);

        if (msg.qty() == null || msg.qty().signum() <= 0) {
            throw new ErpTranslationException(ERR_INVALID, "qty must be positive");
        }
        String action = normalizeAction(msg.action());
        long version = msg.externalVersion() == null ? 0L : msg.externalVersion();

        return new ProductOrderCommand(
                OrderSource.ERP, system, orderNo, lineNo, version,
                msg.orderName(), productCode, msg.productVersion(), msg.productDescription(),
                msg.qty(), uom, priority, parseTime(msg.dueAt(), "dueAt"),
                parseTime(msg.plannedStartAt(), "plannedStartAt"),
                parseTime(msg.plannedEndAt(), "plannedEndAt"),
                action, payloadRef);
    }

    private String lookup(MappingType type, String system, String externalCode, String siteCode) {
        List<ErpCodeMapping> rows = mappingRepository
                .findAllByExternalSystemAndMappingTypeAndExternalCodeAndEnabledTrueAndDeletedFalse(
                        system, type, externalCode);
        String scoped = rows.stream()
                .filter(r -> siteCode != null && siteCode.equals(r.getSiteCode()))
                .map(ErpCodeMapping::getInternalCode)
                .findFirst().orElse(null);
        if (scoped != null) {
            return scoped;
        }
        return rows.stream()
                .filter(r -> r.getSiteCode() == null || r.getSiteCode().isBlank())
                .map(ErpCodeMapping::getInternalCode)
                .findFirst()
                .orElseThrow(() -> new ErpTranslationException(ERR_MAPPING,
                        type + ":" + system + ":" + externalCode));
    }

    private Integer priority(String system, String external, String siteCode) {
        if (external == null || external.isBlank()) {
            return DEFAULT_PRIORITY;
        }
        String internal = lookup(MappingType.PRIORITY, system, external, siteCode);
        try {
            return Integer.valueOf(internal);
        } catch (NumberFormatException e) {
            throw new ErpTranslationException(ERR_INVALID, "priority mapping is not numeric: " + internal);
        }
    }

    private static String normalizeAction(String action) {
        if (action == null || action.isBlank()) {
            return ProductOrderCommand.ACTION_UPSERT;
        }
        if (ProductOrderCommand.ACTION_UPSERT.equalsIgnoreCase(action)) {
            return ProductOrderCommand.ACTION_UPSERT;
        }
        if (ProductOrderCommand.ACTION_CANCEL.equalsIgnoreCase(action)) {
            return ProductOrderCommand.ACTION_CANCEL;
        }
        throw new ErpTranslationException(ERR_INVALID, "unknown action: " + action);
    }

    private static LocalDateTime parseTime(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.ofInstant(Instant.parse(value), java.time.ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value);
            } catch (DateTimeParseException e) {
                throw new ErpTranslationException(ERR_INVALID, "invalid " + field + ": " + value);
            }
        }
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ErpTranslationException(ERR_INVALID, field + " is required");
        }
        return value;
    }
}
