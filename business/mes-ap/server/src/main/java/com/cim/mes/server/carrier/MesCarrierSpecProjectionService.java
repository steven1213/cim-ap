package com.cim.mes.server.carrier;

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
 * MDS 载具规格发布事件的消费端：解析载荷 → 幂等落规格投影（载具管理设计 v2 §3.3）。
 *
 * <p><b>幂等双保险</b>（与 {@code MdProjectionService} 同构）：框架层
 * {@code IdempotencyStore} 按 eventId 去重；业务层按 {@code (CARRIER_SPEC, spec_code)}
 * 唯一键 + mds_version 单调门再去重一次——即使换 broker / 换消费组也不会回退或重复落表。</p>
 *
 * <p>DISABLED 语义：投影标记不可选（批量创建选型过滤），存量实例不受影响；
 * 不删除投影行（保留展示与履历溯源）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MesCarrierSpecProjectionService {

    /** MDS 载具规格发布主题（与 MDS 发布侧 CarrierSpecEventPublisher.TOPIC 对齐；本 AP 自持常量）。 */
    public static final String TOPIC_CARRIER_SPEC = "mds.carrier.spec.changed";
    /** 消费组：与通用主数据投影同组（同一 MES 实例消费）。 */
    public static final String GROUP_MES_PROJECTION = "mes-projection";
    /** 业务幂等键域编码。 */
    public static final String DOMAIN_CARRIER_SPEC = "CARRIER_SPEC";
    public static final String STATE_ACTIVE = "ACTIVE";

    private final MesCarrierSpecRepository repository;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    /** 应用结果（供测试断言，不暴露为 API）。 */
    public enum Outcome { APPLIED, UPDATED, SKIPPED_DUPLICATE, SKIPPED_STALE }

    /**
     * MQ 入口：框架在调用前已做 eventId 幂等 + 重试 + 死信包裹。
     * 业务方法只处理「收到一次」的语义。
     */
    @MqListener(topic = TOPIC_CARRIER_SPEC, group = GROUP_MES_PROJECTION)
    public void onCarrierSpecChanged(IntegrationEvent event) {
        try {
            MesCarrierSpecChangedPayload payload =
                    objectMapper.readValue(event.payload(), MesCarrierSpecChangedPayload.class);
            apply(payload);
        } catch (Exception e) {
            // 抛 RuntimeException 交框架重试/死信，不吞
            throw new IllegalStateException("解析 MDS 载具规格事件失败: eventId=" + event.id(), e);
        }
    }

    /** 幂等应用一条投影：仅当 mdsVersion 单调不减时落表。 */
    @Transactional
    public Outcome apply(MesCarrierSpecChangedPayload p) {
        Optional<MesCarrierSpec> existing = repository.findBySpecCodeAndDeletedFalse(p.specCode());

        if (existing.isPresent()) {
            MesCarrierSpec row = existing.get();
            if (p.version() <= row.getMdsVersion()) {
                log.debug("[mes-carrier-spec] 跳过重复/过期版本: spec={} incoming={} local={}",
                        p.specCode(), p.version(), row.getMdsVersion());
                return p.version() == row.getMdsVersion()
                        ? Outcome.SKIPPED_DUPLICATE : Outcome.SKIPPED_STALE;
            }
            copy(p, row);
            row.setSyncedAt(LocalDateTime.now());
            repository.save(row);
            return Outcome.UPDATED;
        }

        MesCarrierSpec row = new MesCarrierSpec();
        row.setId(idGenerator.nextId());
        copy(p, row);
        row.setSyncedAt(LocalDateTime.now());
        repository.save(row);
        log.info("[mes-carrier-spec] 落表: spec={} state={} version={}", p.specCode(), p.state(), p.version());
        return Outcome.APPLIED;
    }

    private static void copy(MesCarrierSpecChangedPayload p, MesCarrierSpec row) {
        row.setSpecCode(p.specCode());
        row.setSpecName(p.specName());
        row.setCarrierType(p.carrierType());
        row.setWaferSize(p.waferSize());
        row.setCapacity(p.capacity());
        row.setCleanLimit(p.cleanLimit());
        row.setUseCountLimit(p.useCountLimit());
        row.setUsageTimeLimitMinutes(p.usageTimeLimitMinutes());
        row.setState(p.state());
        row.setMdsVersion(p.version());
    }
}
