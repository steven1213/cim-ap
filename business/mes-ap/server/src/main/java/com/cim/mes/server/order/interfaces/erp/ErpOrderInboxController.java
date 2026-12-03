package com.cim.mes.server.order.interfaces.erp;

import java.util.List;

import com.cim.mes.server.console.MesPermissions;
import com.cim.spring.support.web.Result;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ERP 集成待办 API：查看失败 case、修好映射后重放、确认丢弃。
 *
 * <p>重放不改坏报文：翻译器重新查映射，成功后领域服务按版本单调门决定落库或跳过。</p>
 */
@RestController
@RequestMapping("/api/v1/mes/order-inbox")
@RequiredArgsConstructor
public class ErpOrderInboxController {

    private final ErpOrderInboxService inboxService;
    private final ErpOrderIngestService ingestService;

    @GetMapping
    @PreAuthorize("hasAuthority('" + MesPermissions.ORDER_INBOX_VIEW + "')")
    public Result<List<ErpOrderInbox>> list() {
        return Result.ok(inboxService.list());
    }

    /** 重放：翻译 + 领域写入成功才关单；失败仍留 PENDING 并累加 retryCount。 */
    @PostMapping("/{caseNo}/retry")
    @PreAuthorize("hasAuthority('" + MesPermissions.ORDER_INBOX_RESOLVE + "')")
    public Result<ErpOrderInbox> retry(@PathVariable String caseNo) {
        ingestService.retry(caseNo);
        return Result.ok(inboxService.require(caseNo));
    }

    @PostMapping("/{caseNo}/discard")
    @PreAuthorize("hasAuthority('" + MesPermissions.ORDER_INBOX_RESOLVE + "')")
    public Result<ErpOrderInbox> discard(@PathVariable String caseNo) {
        return Result.ok(inboxService.discard(caseNo, "console"));
    }
}
