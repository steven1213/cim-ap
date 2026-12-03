package com.cim.mes.server.execution;

import java.time.LocalDateTime;

import com.cim.core.port.IdGenerator;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 设备状态履历单点记录器（设备执行域设计 §2.2）——append-only 只插入不更新，
 * 照 {@link MesLotStepHistRecorder} 纪律。投影下发（PROJECTION）与执行事务
 * （TRACK_IN/TRACK_OUT）统一走此入口，保证履历形态一致。
 */
@Component
@RequiredArgsConstructor
public class MesEquipmentHistRecorder {

    public static final String SOURCE_INIT = "INIT";
    public static final String SOURCE_PROJECTION = "PROJECTION";
    public static final String SOURCE_TRACK_IN = "TRACK_IN";
    public static final String SOURCE_TRACK_OUT = "TRACK_OUT";

    private final MesEquipmentStateHistRepository histRepository;
    private final IdGenerator idGenerator;

    /** 追加一条状态切换履历（caller 须在事务内；from=to 合法——INIT 场景）。 */
    public void append(String equipmentCode, String fromState, String toState,
                       String reasonCode, String remark, String source) {
        MesEquipmentStateHist hist = new MesEquipmentStateHist();
        hist.setId(idGenerator.nextId());
        hist.setEquipmentCode(equipmentCode);
        hist.setFromState(fromState);
        hist.setToState(toState);
        hist.setReasonCode(reasonCode);
        hist.setRemark(remark);
        hist.setSource(source);
        hist.setOccurredAt(LocalDateTime.now());
        histRepository.save(hist);
    }
}
