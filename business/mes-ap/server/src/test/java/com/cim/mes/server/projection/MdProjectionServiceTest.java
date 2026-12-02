package com.cim.mes.server.projection;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.cim.core.port.IdGenerator;
import com.cim.mq.core.IntegrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/**
 * MES 投影消费验收：幂等键 + 版本单调 + 事件解析。
 *
 * <p>不同 H2 库名防串库（平台测试约定）；MQ 关闭只影响自动监听注册，
 * 本测试直接调 {@code apply}/{@code onMdReleased} 验业务语义。</p>
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mes-projection-test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "cim.mq.enabled=false"
})
class MdProjectionServiceTest {

    @Autowired
    private MdProjectionService service;

    @Autowired
    private MesMdProjectionRepository repository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void firstApplyCreatesProjection() {
        repository.deleteAll();
        MdReleasedPayload p = payload("rel-1", "FLOW", "FLOW-001", 1L, "ACTIVE");

        assertThat(service.apply(p)).isEqualTo(MdProjectionService.Outcome.APPLIED);
        assertThat(repository.findByDomainAndEntityIdAndDeletedFalse("FLOW", "mds-FLOW-001")).isPresent()
                .get().satisfies(row -> {
                    assertThat(row.getEntityCode()).isEqualTo("FLOW-001");
                    assertThat(row.getMdsVersion()).isEqualTo(1L);
                    assertThat(row.getSiteCode()).isEqualTo("CD-SITE");
                });
    }

    @Test
    void duplicateAndStaleVersionsAreSkipped() {
        repository.deleteAll();
        MdReleasedPayload p1 = payload("rel-2", "FLOW", "FLOW-002", 5L, "ACTIVE");
        assertThat(service.apply(p1)).isEqualTo(MdProjectionService.Outcome.APPLIED);

        // 同一 releaseId + entityId + 同版本 → 重复
        assertThat(service.apply(p1)).isEqualTo(MdProjectionService.Outcome.SKIPPED_DUPLICATE);
        // 旧版本（乱序投递）→ 丢弃，不回退
        assertThat(service.apply(payload("rel-2", "FLOW", "FLOW-002", 3L, "ACTIVE")))
                .isEqualTo(MdProjectionService.Outcome.SKIPPED_STALE);
        assertThat(repository.findByDomainAndEntityIdAndDeletedFalse("FLOW", "mds-FLOW-002").orElseThrow()
                .getMdsVersion()).isEqualTo(5L);
        // 新版本 → 更新（不同 releaseId 也算不同实体实例，同一实体应保持 releaseId 稳定）
        assertThat(service.apply(payload("rel-2", "FLOW", "FLOW-002", 6L, "ACTIVE")))
                .isEqualTo(MdProjectionService.Outcome.UPDATED);
    }

    @Test
    void sameEntityAcrossReleasesKeepsOneProjectionAtLatestVersion() {
        repository.deleteAll();
        service.apply(payload("rel-3", "FLOW", "FLOW-003", 1L, "ACTIVE"));
        service.apply(payload("rel-4", "FLOW", "FLOW-003", 2L, "DISABLED"));

        List<MesMdProjection> rows = repository.lookup("FLOW", "CD-SITE", null);
        assertThat(rows).hasSize(1);
        MesMdProjection row = rows.get(0);
        assertThat(row.getReleaseId()).isEqualTo("rel-4");   // 批次锚点更新为最新
        assertThat(row.getState()).isEqualTo("DISABLED");
        assertThat(row.getMdsVersion()).isEqualTo(2L);
    }

    @Test
    void mqListenerParsesEnvelopePayload() throws Exception {
        repository.deleteAll();
        MdReleasedPayload p = payload("rel-5", "FLOW", "FLOW-005", 2L, "ACTIVE");
        IntegrationEvent event = IntegrationEvent.builder()
                .topic(MdProjectionService.TOPIC_MD_RELEASED)
                .type("MD_RELEASED")
                .aggregateType("MD_RELEASE")
                .aggregateId("rel-5")
                .version(1L)
                .payloadType(MdReleasedPayload.class.getName())
                .payload(objectMapper.writeValueAsString(p))
                .build();

        service.onMdReleased(event);
        assertThat(repository.findByDomainAndEntityIdAndDeletedFalse("FLOW", "mds-FLOW-005")).isPresent();
    }

    private static MdReleasedPayload payload(
            String releaseId, String domain, String code, long version, String state) {
        return new MdReleasedPayload(releaseId, domain, "CD-SITE", "mds-" + code,
                code, version, state, "测试流程", null, "2026-12-02T00:00:00Z");
    }
}
