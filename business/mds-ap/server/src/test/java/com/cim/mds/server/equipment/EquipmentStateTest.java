package com.cim.mds.server.equipment;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设备专用改状态（changeState）集成测试（V10，设备执行域设计 §5.2）：
 * E30 迁移守门（不在 allowlist → 409）、UDT/SDT 原因必填（400）、
 * 原因码治理（不存在 404）、同态幂等、null 初态直改。
 *
 * <p>状态模型种子 V10：EQUIPMENT 六态 15 条标准转换（SBY 枢纽；SDT 只能 →SBY），
 * 故 SDT→PRD 必被拒。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mds-equipment-state-it;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration",
        "cim.notify.enabled=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EquipmentStateTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    private static String eqpId;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private String state(String newState, String reason, String remark) throws Exception {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("stateCode", newState);
        if (reason != null) {
            body.put("reasonCode", reason);
        }
        if (remark != null) {
            body.put("remark", remark);
        }
        String resp = mvc.perform(post("/api/v1/mds/equipments/" + eqpId + "/state")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(body)))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return resp;
    }

    @Test
    @Order(1)
    void createEquipmentThenChangeStateNullToSby() throws Exception {
        mvc.perform(post("/api/v1/mds/equipment-classes").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "classCode", "ST-TESTP", "className", "状态测试机", "kindCode", "TEST",
                                "equipClassCode", "TESTER"))))
                .andExpect(status().isOk());
        String eqpJson = mvc.perform(post("/api/v1/mds/equipments").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentCode", "EQP-STATE-01", "equipmentName", "状态测试机 #1",
                                "classCode", "ST-TESTP", "locationType", "STAGE",
                                "locationId", "seed-stage-01", "controlMode", "ONLINE_LOCAL"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        eqpId = om.readTree(eqpJson).path("data").path("id").asText();
        assertThat(eqpId).isNotBlank();

        // 初态为空（null）→ 迁移守门直通 → 落 SBY
        String body = state("SBY", null, null);
        assertThat(om.readTree(body).path("data").path("stateCode").asText()).isEqualTo("SBY");
    }

    @Test
    @Order(2)
    void sameStateIsIdempotent() throws Exception {
        String body = state("SBY", null, null);
        assertThat(om.readTree(body).path("data").path("stateCode").asText()).isEqualTo("SBY");
    }

    @Test
    @Order(3)
    void illegalTransitionIsRejected() throws Exception {
        // SBY→SDT 合法（allowlist 第 5 条）→ 落 SDT
        String toSdt = state("SDT", null, "计划保养");
        assertThat(om.readTree(toSdt).path("data").path("stateCode").asText()).isEqualTo("SDT");
        // SDT 只能 →SBY（V10 种子 15 条 allowlist）；SDT→PRD 不在 allowlist → 409
        assertThat(state("PRD", null, null).contains("2004")).isTrue();
        // SDT→SBY 恢复 → 200
        String back = state("SBY", null, null);
        assertThat(om.readTree(back).path("data").path("stateCode").asText()).isEqualTo("SBY");
    }

    @Test
    @Order(4)
    void downtimeWithoutReasonIsRejectedThenAcceptedWithRemark() throws Exception {
        // SBY→UDT 无原因无备注 → 400
        assertThat(state("UDT", null, null).contains("2000")).isTrue();
        // 带备注 → 200（备注兜底口径）
        String body = state("UDT", null, "突发故障：传送带卡死");
        assertThat(om.readTree(body).path("data").path("stateCode").asText()).isEqualTo("UDT");
    }

    @Test
    @Order(5)
    void reasonCodeMustExistAndBeEnabled() throws Exception {
        // UDT→SBY 修复 + 不存在的原因码 → 404
        assertThat(state("SBY", "REASON-GHOST", null).contains("2001")).isTrue();
        // UDT→SBY 修复（无原因，非停机目标不强制）→ 200
        String body = state("SBY", null, null);
        assertThat(om.readTree(body).path("data").path("stateCode").asText()).isEqualTo("SBY");
    }
}
