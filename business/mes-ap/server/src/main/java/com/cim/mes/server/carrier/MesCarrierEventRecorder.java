package com.cim.mes.server.carrier;

import java.time.LocalDateTime;
import java.util.List;

import com.cim.core.port.IdGenerator;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 载具履历写入口——单点实现「只追加、不更新、不删除」（照 LotEventRecorder 模式）。
 *
 * <p>状态流转与阈值告警全部以新增行表达；历史行不可修改（质量追溯事实源）。</p>
 */
@Component
@RequiredArgsConstructor
public class MesCarrierEventRecorder {

    private final MesCarrierEventRepository eventRepository;
    private final IdGenerator idGenerator;

    /** 追加一条履历（detail 为 JSON 字符串，可空）。 */
    public void append(String carrierNo, CarrierEventType type, CarrierStatus from, CarrierStatus to,
                       String lotNo, String detail) {
        MesCarrierEvent event = new MesCarrierEvent();
        event.setId(idGenerator.nextId());
        event.setCarrierNo(carrierNo);
        event.setEventType(type);
        event.setBeforeStatus(from);
        event.setAfterStatus(to);
        event.setLotNo(lotNo);
        event.setDetail(detail);
        event.setOccurredAt(LocalDateTime.now());
        eventRepository.save(event);
    }

    public List<MesCarrierEvent> events(String carrierNo) {
        return eventRepository.findByCarrierNoAndDeletedFalseOrderByOccurredAtAscIdAsc(carrierNo);
    }
}
