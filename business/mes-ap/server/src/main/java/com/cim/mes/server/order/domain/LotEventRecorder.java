package com.cim.mes.server.order.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.cim.core.port.IdGenerator;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 批次履历写入口——产品批次与 NPW 批次共用，保证「只追加、不更新、不删除」单点实现。
 *
 * <p>履历是质量追溯的事实源；撤销/重放都靠新增一行表达，不修改历史行。</p>
 */
@Component
@RequiredArgsConstructor
public class LotEventRecorder {

    private final LotEventRepository eventRepository;
    private final IdGenerator idGenerator;

    public void append(Lot lot, String type, Enum<?> from, Enum<?> to,
                       BigDecimal delta, String reason, String traceId) {
        append(lot.getLotNo(), type, from, to, delta, reason, traceId);
    }

    public void append(String lotNo, String type, Enum<?> from, Enum<?> to,
                       BigDecimal delta, String reason, String traceId) {
        LocalDateTime now = LocalDateTime.now();
        LotEvent event = new LotEvent();
        event.setId(idGenerator.nextId());
        event.setEventNo("LTE-" + event.getId());
        event.setLotNo(lotNo);
        event.setEventType(type);
        event.setFromStatus(from == null ? null : from.name());
        event.setToStatus(to == null ? null : to.name());
        event.setQtyDelta(delta);
        event.setReasonCode(reason);
        event.setOccurredAt(now);
        event.setTraceId(traceId);
        eventRepository.save(event);
    }

    public List<LotEvent> events(String lotNo) {
        return eventRepository.findByLotNoAndDeletedFalseOrderByOccurredAtAsc(lotNo);
    }
}
