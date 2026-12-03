package com.cim.mes.server.execution;

import java.time.LocalDateTime;
import java.util.Optional;

import com.cim.core.port.IdGenerator;
import com.cim.mq.core.IntegrationEvent;
import com.cim.mq.listener.MqListener;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * MDS 设备事件的消费端：解析载荷 → 幂等落设备投影（设备执行域设计 §2.3）。
 *
 * <p><b>幂等口径</b>：框架层 eventId 去重；业务层 {@code (EQUIPMENT, equipment_code)}
 * 唯一键 + mds_version 单调门（仅接受 &gt; 当前值，重复/乱序跳过）。</p>
 *
 * <p><b>状态覆盖语义</b>（设计 §0.2 裁决 2）：state_code 覆盖写 + 履历
 * source=PROJECTION——MDS 人工改状态是主数据级修正，优先于 MES 执行态自动账。
 * stateCode 未变化时仅更新主数据字段，不记履历。</p>
 *
 * <p><b>DISABLED 语义</b>：state=DISABLED 时投影行保留（state_code 照常覆盖），
 * 查询/校验以 DISABLED 拦截（TrackIn eqpDisabled），不删行可追溯。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MesEquipmentProjectionService {

    /** MDS 设备发布主题（与 MDS 发布侧 EquipmentEventPublisher.TOPIC 对齐；本 AP 自持常量）。 */
    public static final String TOPIC_EQUIPMENT = "mds.equipment.changed";
    public static final String GROUP_MES_PROJECTION = "mes-projection";
    public static final String STATE_ACTIVE = "ACTIVE";
    public static final String STATE_DISABLED = "DISABLED";

    private final MesEquipmentRepository equipmentRepository;
    private final MesEquipmentHistRecorder histRecorder;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    /** 应用结果（供测试断言，不暴露为 API）。 */
    public enum Outcome { APPLIED, UPDATED, MARKED_DISABLED, SKIPPED_DUPLICATE, SKIPPED_STALE }

    /** MQ 入口：框架在调用前已做 eventId 幂等 + 重试 + 死信包裹。 */
    @MqListener(topic = TOPIC_EQUIPMENT, group = GROUP_MES_PROJECTION)
    public void onEquipmentChanged(IntegrationEvent event) {
        try {
            MesEquipmentChangedPayload payload =
                    objectMapper.readValue(event.payload(), MesEquipmentChangedPayload.class);
            apply(payload);
        } catch (Exception e) {
            // 抛 RuntimeException 交框架重试/死信，不吞
            throw new IllegalStateException("解析 MDS 设备事件失败: eventId=" + event.id(), e);
        }
    }

    /** 幂等应用一条设备投影：仅当 mdsVersion 单调不减时落表；状态变化记履历。 */
    @Transactional
    public Outcome apply(MesEquipmentChangedPayload p) {
        Optional<MesEquipment> existing = equipmentRepository
                .findByEquipmentCodeAndDeletedFalse(p.equipmentCode());

        if (existing.isPresent()) {
            MesEquipment row = existing.get();
            if (p.version() <= row.getMdsVersion()) {
                log.debug("[mes-equipment] 跳过重复/过期版本: eqp={} incoming={} local={}",
                        p.equipmentCode(), p.version(), row.getMdsVersion());
                return p.version() == row.getMdsVersion()
                        ? Outcome.SKIPPED_DUPLICATE : Outcome.SKIPPED_STALE;
            }
            boolean stateChanged = !p.stateCode().equals(row.getStateCode());
            if (stateChanged) {
                histRecorder.append(row.getEquipmentCode(), row.getStateCode(), p.stateCode(),
                        null, STATE_DISABLED.equals(p.state()) ? "DISABLED" : null,
                        MesEquipmentHistRecorder.SOURCE_PROJECTION);
            }
            copy(p, row);
            row.setSyncedAt(LocalDateTime.now());
            equipmentRepository.save(row);
            log.info("[mes-equipment] 更新投影: eqp={} state={} version={}",
                    p.equipmentCode(), p.state(), p.version());
            return STATE_DISABLED.equals(p.state()) ? Outcome.MARKED_DISABLED : Outcome.UPDATED;
        }

        MesEquipment row = new MesEquipment();
        row.setId(idGenerator.nextId());
        copy(p, row);
        row.setSyncedAt(LocalDateTime.now());
        equipmentRepository.save(row);
        histRecorder.append(p.equipmentCode(), p.stateCode(), p.stateCode(), null, null,
                MesEquipmentHistRecorder.SOURCE_INIT);
        log.info("[mes-equipment] 落表: eqp={} state={} version={}",
                p.equipmentCode(), p.state(), p.version());
        return Outcome.APPLIED;
    }

    private static void copy(MesEquipmentChangedPayload p, MesEquipment row) {
        row.setEquipmentCode(p.equipmentCode());
        row.setEquipmentName(p.equipmentName());
        row.setClassCode(p.classCode());
        row.setWaferSizes(p.waferSizes());
        row.setBatchMin(p.batchMin());
        row.setBatchMax(p.batchMax());
        row.setStateCode(p.stateCode());
        row.setState(p.state());
        row.setMdsVersion(p.version());
    }
}
