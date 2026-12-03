package com.cim.mes.server.order.interfaces.erp;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.cim.core.port.IdGenerator;
import com.cim.spring.support.web.BizException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 待办箱写入 / 重放。
 *
 * <p>写 inbox 用 REQUIRES_NEW：即使领域事务已回滚，错误 case 仍能落库。
 * 重放只重新走翻译 + 领域服务，不改坏报文。</p>
 */
@Service
@RequiredArgsConstructor
public class ErpOrderInboxService {

    private final ErpOrderInboxRepository repository;
    private final IdGenerator idGenerator;

    @Transactional(readOnly = true)
    public List<ErpOrderInbox> list() {
        return repository.findByDeletedFalseOrderByCreateTimeDesc();
    }

    @Transactional(readOnly = true)
    public ErpOrderInbox require(String caseNo) {
        return repository.findByCaseNoAndDeletedFalse(caseNo)
                .orElseThrow(() -> new IllegalArgumentException("inbox case not found: " + caseNo));
    }

    /** 记录一次永久性失败；同一业务键 + 版本只保留一条 case。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ErpOrderInbox record(String sourceSystem, String externalOrderNo, String lineNo, long version,
                                String eventId, String rawPayload, String errorCode, String errorMessage) {
        String system = sourceSystem == null || sourceSystem.isBlank() ? "UNKNOWN" : sourceSystem;
        String orderNo = externalOrderNo == null || externalOrderNo.isBlank()
                ? (eventId == null ? "UNKNOWN" : eventId) : externalOrderNo;
        Optional<ErpOrderInbox> found = repository
                .findBySourceSystemAndExternalOrderNoAndExternalLineNoAndExternalVersionAndDeletedFalse(
                        system, orderNo, lineNo, version);

        ErpOrderInbox row = found.orElseGet(ErpOrderInbox::new);
        if (found.isEmpty()) {
            String id = idGenerator.nextId();
            row.setId(id);
            row.setCaseNo("INBOX-" + id);
            row.setSourceSystem(system);
            row.setExternalOrderNo(orderNo);
            row.setExternalLineNo(lineNo);
            row.setExternalVersion(version);
            row.setStatus(ErpOrderInbox.STATUS_PENDING);
            row.setRetryCount(0);
        }
        row.setEventId(eventId);
        row.setRawPayload(truncate(rawPayload));
        row.setErrorCode(errorCode);
        row.setErrorMessage(truncateMessage(errorMessage));
        row.setRetryCount((row.getRetryCount() == null ? 0 : row.getRetryCount()) + 1);
        row.setStatus(ErpOrderInbox.STATUS_PENDING);
        row.setResolvedBy(null);
        row.setResolvedAt(null);
        return repository.save(row);
    }

    /** 重放成功后关单。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ErpOrderInbox resolve(String caseNo, String operator) {
        ErpOrderInbox row = require(caseNo);
        row.setStatus(ErpOrderInbox.STATUS_RESOLVED);
        row.setResolvedBy(operator);
        row.setResolvedAt(LocalDateTime.now());
        return repository.save(row);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ErpOrderInbox discard(String caseNo, String operator) {
        ErpOrderInbox row = require(caseNo);
        row.setStatus(ErpOrderInbox.STATUS_DISCARDED);
        row.setResolvedBy(operator);
        row.setResolvedAt(LocalDateTime.now());
        return repository.save(row);
    }

    public static String errorCodeOf(Exception e) {
        if (e instanceof ErpTranslationException te) {
            return te.code();
        }
        if (e instanceof BizException be) {
            return String.valueOf(be.getBizCode().getCode());
        }
        return e.getClass().getSimpleName();
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 4000 ? value : value.substring(0, 4000);
    }

    private static String truncateMessage(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 512 ? value : value.substring(0, 512);
    }
}
