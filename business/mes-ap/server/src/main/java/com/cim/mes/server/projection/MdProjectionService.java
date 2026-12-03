package com.cim.mes.server.projection;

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
 * MDS 发布事件的消费端：解析载荷 → 幂等落执行态投影。
 *
 * <p><b>幂等双保险</b>：框架层 {@code IdempotencyStore} 按 eventId 去重（at-least-once → 一次处理）；
 * 业务层按 {@code domain + entityId} 唯一键 + 版本单调门再去重一次——
 * 即使换 broker / 换消费组也不会回退或重复落表。
 * 设计依据：docs/business/mes-ap/server/mds-mes-integration-design.md §3.3/§5。</p>
 *
 * <p><b>不回 ACK</b>：P1 边界只做投影；`mds_md_delivery` 回执/对账属 P2
 * （md-distribution-design §9），现阶段不做半个。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MdProjectionService {

    /** MDS 发布主题（与 mds-mes-integration-design §3.1 对齐）。 */
    public static final String TOPIC_MD_RELEASED = "mds.md.released";
    /** 消费组：同组内负载均衡；MES 只需一个消费实例。 */
    public static final String GROUP_MES_PROJECTION = "mes-projection";

    /** 域编码（与 MDS 发布侧契约对齐；本 AP 自持常量，禁跨 AP 直引发布方类）。 */
    public static final String DOMAIN_PRODUCT = "PRODUCT";
    public static final String STATE_ACTIVE = "ACTIVE";

    private final MesMdProjectionRepository repository;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    /** 应用结果（供测试断言，不暴露为 API）。 */
    public enum Outcome { APPLIED, UPDATED, SKIPPED_DUPLICATE, SKIPPED_STALE }

    /**
     * MQ 入口：框架在调用前已做 eventId 幂等 + 重试 + 死信包裹。
     * 业务方法只处理「收到一次」的语义。
     */
    @MqListener(topic = TOPIC_MD_RELEASED, group = GROUP_MES_PROJECTION)
    public void onMdReleased(IntegrationEvent event) {
        try {
            MdReleasedPayload payload = objectMapper.readValue(event.payload(), MdReleasedPayload.class);
            apply(payload);
        } catch (Exception e) {
            // 抛 RuntimeException 交框架重试/死信，不吞
            throw new IllegalStateException("解析 MDS 发布事件失败: eventId=" + event.id(), e);
        }
    }

    /** 幂等应用一条投影：仅当 mdsVersion 单调不减时落表。 */
    @Transactional
    public Outcome apply(MdReleasedPayload p) {
        String key = p.domain() + ":" + p.entityId();
        Optional<MesMdProjection> existing = repository.findByDomainAndEntityIdAndDeletedFalse(p.domain(), p.entityId());

        if (existing.isPresent()) {
            MesMdProjection row = existing.get();
            if (p.mdsVersion() <= row.getMdsVersion()) {
                log.debug("[mes-projection] 跳过重复/过期版本: key={} incoming={} local={}",
                        key, p.mdsVersion(), row.getMdsVersion());
                return p.mdsVersion() == row.getMdsVersion()
                        ? Outcome.SKIPPED_DUPLICATE : Outcome.SKIPPED_STALE;
            }
            copy(p, row);
            row.setSyncedAt(LocalDateTime.now());
            repository.save(row);
            return Outcome.UPDATED;
        }

        MesMdProjection row = new MesMdProjection();
        row.setId(idGenerator.nextId());
        copy(p, row);
        row.setSyncedAt(LocalDateTime.now());
        repository.save(row);
        log.info("[mes-projection] 落表: domain={} code={} version={}", p.domain(), p.entityCode(), p.mdsVersion());
        return Outcome.APPLIED;
    }

    private static void copy(MdReleasedPayload p, MesMdProjection row) {
        row.setReleaseId(p.releaseId());
        row.setEntityId(p.entityId());
        row.setEntityCode(p.entityCode());
        row.setDomain(p.domain());
        row.setSiteCode(p.siteCode());
        row.setState(p.state());
        row.setName(p.name());
        row.setMdsVersion(p.mdsVersion());
        row.setPayloadRef(p.payloadRef());
    }
}
