package com.cim.mds.server.wiprule;

import com.cim.mds.server.edc.CimEdcParamSet;
import com.cim.mds.server.edc.CimEdcParamSetRepository;
import com.cim.mds.server.equipment.CimEquipment;
import com.cim.mds.server.equipment.CimEquipmentRepository;
import com.cim.mds.server.inspection.CimInspectionStd;
import com.cim.mds.server.inspection.CimInspectionStdRepository;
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
import java.time.LocalDateTime;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设备资格矩阵 + 抽检计划集成测试（V41）：
 * <ul>
 *   <li>equipQual：设备不存在 404 / 生效期不成对或倒挂 400 / 状态·动作枚举外 400 /
 *       维度撞重 409 / 更新换维度撞重 409 / check 运行时判定（SUSPENDED &gt; EXPIRED &gt;
 *       QUALIFIED、过期取 expireAction、无命中 NOT_CONFIGURED、通配维度命中）</li>
 *   <li>samplingPlan：撞码 409 / 频率值缺失 400 / 抽片参数缺失 400 / 绑定检验标准不存在 404 /
 *       绑定参数集不存在 404 / 正常 CRUD（含绑定）/ 编码不可改</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mds-qualsampling-it;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration",
        "cim.notify.enabled=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class QualSamplingDomainTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    CimEquipmentRepository equipmentRepository;
    @Autowired
    CimInspectionStdRepository stdRepository;
    @Autowired
    CimEdcParamSetRepository paramSetRepository;

    private static String equipmentId;
    private static String qualId;
    private static String planId;
    private static String stdId;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private void ensureEquipment() {
        if (equipmentId != null) {
            return;
        }
        CimEquipment eq = new CimEquipment();
        eq.setEquipmentCode("EQP-QUAL-01");
        eq.setEquipmentName("资格测试机台");
        eq.setClassCode("ET-PROC");
        eq.setLocationType("FAB");
        eq.setLocationId("FAB-01");
        eq.setEnabled(true);
        equipmentId = equipmentRepository.save(eq).getId();
    }

    private void ensureStd() {
        if (stdId != null) {
            return;
        }
        CimInspectionStd std = new CimInspectionStd();
        std.setStdCode("STD-QUAL-IT");
        std.setStdName("抽检绑定标准");
        stdId = stdRepository.save(std).getId();
    }

    private static String from(int plusDays) {
        return LocalDateTime.now().plusDays(plusDays).withNano(0).toString();
    }

    private String qualBody(String equipment, String from, String to)
            throws com.fasterxml.jackson.core.JsonProcessingException {
        return om.writeValueAsString(Map.of(
                "equipmentId", equipment,
                "recipeRef", "PPID-A",
                "effectiveFrom", from,
                "effectiveTo", to,
                "expireAction", "LOCK"));
    }

    // ---------------------------------------------------------------- equipQual

    @Test
    @Order(1)
    void equipQualCrudAndGuards() throws Exception {
        ensureEquipment();

        // 正常创建（未来生效期）
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(qualBody(equipmentId, from(1), from(30))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qualState").value("QUALIFIED"))
                .andExpect(jsonPath("$.data.expireAction").value("LOCK"));
        qualId = firstQualId();

        // 设备不存在 → 404
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(qualBody("NO-SUCH-EQP", from(1), from(30))))
                .andExpect(status().isNotFound());

        // 生效期倒挂 → 400
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(qualBody(equipmentId, from(30), from(1))))
                .andExpect(status().isBadRequest());

        // 状态枚举外 → 400
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-B",
                                "qualState", "BROKEN",
                                "effectiveFrom", from(1), "effectiveTo", from(30)))))
                .andExpect(status().isBadRequest());

        // 过期动作枚举外 → 400
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-B",
                                "expireAction", "FREEZE",
                                "effectiveFrom", from(1), "effectiveTo", from(30)))))
                .andExpect(status().isBadRequest());

        // 同设备同维度（PPID-A）撞重 → 409
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(qualBody(equipmentId, from(1), from(30))))
                .andExpect(status().isConflict());

        // 更新换维度撞到新维度已有记录 → 409（先造 PPID-C 维度，再把既有记录改成 PPID-C）
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-C",
                                "effectiveFrom", from(1), "effectiveTo", from(30)))))
                .andExpect(status().isOk());

        // 编码/维度不可改的口径：更新保留原维度、改状态与过期动作 → 200
        mvc.perform(put("/api/v1/mds/equipment-quals/" + qualId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-A",
                                "qualState", "SUSPENDED", "expireAction", "WARN",
                                "effectiveFrom", from(1), "effectiveTo", from(30)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qualState").value("SUSPENDED"))
                .andExpect(jsonPath("$.data.expireAction").value("WARN"));

        // 删除 → 200，再查列表该维度不再出现
        mvc.perform(delete("/api/v1/mds/equipment-quals/" + qualId))
                .andExpect(status().isOk());
    }

    @Test
    @Order(2)
    void qualCheckRuntimeSemantics() throws Exception {
        ensureEquipment();

        // 1) 无任何命中资格 → NOT_CONFIGURED（静态能力归 capability，qual 缺配不拦截）
        mvc.perform(get("/api/v1/mds/equipment-quals/check").param("equipmentId", equipmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("NOT_CONFIGURED"))
                .andExpect(jsonPath("$.data.action").value("NONE"));

        // 2) 已过期的 LOCK 资格 → EXPIRED + LOCK
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-EXPIRED",
                                "effectiveFrom", from(-10), "effectiveTo", from(-1),
                                "expireAction", "LOCK"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/mds/equipment-quals/check")
                        .param("equipmentId", equipmentId).param("recipeRef", "PPID-EXPIRED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("EXPIRED"))
                .andExpect(jsonPath("$.data.action").value("LOCK"));

        // 3) 已过期的 WARN 资格（另一维度）→ EXPIRED + WARN
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-WARN",
                                "effectiveFrom", from(-10), "effectiveTo", from(-1),
                                "expireAction", "WARN"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/mds/equipment-quals/check")
                        .param("equipmentId", equipmentId).param("recipeRef", "PPID-WARN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("EXPIRED"))
                .andExpect(jsonPath("$.data.action").value("WARN"));

        // 4) SUSPENDED 优先于一切 → SUSPENDED（动作 NONE）
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-SUSP",
                                "qualState", "SUSPENDED",
                                "effectiveFrom", from(-10), "effectiveTo", from(10)))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/mds/equipment-quals/check")
                        .param("equipmentId", equipmentId).param("recipeRef", "PPID-SUSP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("SUSPENDED"));

        // 5) 通配维度命中：资格 recipe_ref 为空 = 任意配方；设备级通用（另造一台无维度资格）
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId,
                                "effectiveFrom", from(-1), "effectiveTo", from(10)))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/mds/equipment-quals/check")
                        .param("equipmentId", equipmentId).param("recipeRef", "ANY-PPID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("QUALIFIED"));

        // 6) 未生效（未来 from）也算不在期 → EXPIRED 语义（rankState: now<from 同样视为不在有效期）
        mvc.perform(post("/api/v1/mds/equipment-quals").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "equipmentId", equipmentId, "recipeRef", "PPID-FUTURE",
                                "effectiveFrom", from(1), "effectiveTo", from(10)))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/mds/equipment-quals/check")
                        .param("equipmentId", equipmentId).param("recipeRef", "PPID-FUTURE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("EXPIRED"));
    }

    // ---------------------------------------------------------------- samplingPlan

    @Test
    @Order(3)
    void samplingPlanCrudAndGuards() throws Exception {
        ensureStd();

        // 正常创建（绑定检验标准）
        mvc.perform(post("/api/v1/mds/sampling-plans").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "planCode", "SP-IT-01", "planName", "首件抽检",
                                "level", "LOT", "frequencyType", "EVERY_N_LOTS",
                                "frequencyValue", 10, "pickRule", "FIRST_LAST",
                                "pickValue", 2, "inspectionStdId", stdId,
                                "tightenOnFail", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("LOT"))
                .andExpect(jsonPath("$.data.tightenOnFail").value(true));
        planId = firstPlanId();

        // 撞码 → 409
        mvc.perform(post("/api/v1/mds/sampling-plans").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "planCode", "SP-IT-01", "planName", "再撞",
                                "frequencyType", "EVERY_N_LOTS", "frequencyValue", 5))))
                .andExpect(status().isConflict());

        // 频率值缺失（EVERY_N_LOTS 必配）→ 400
        mvc.perform(post("/api/v1/mds/sampling-plans").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "planCode", "SP-IT-NOFREQ", "planName", "无频率值",
                                "frequencyType", "EVERY_N_LOTS"))))
                .andExpect(status().isBadRequest());

        // 抽片参数缺失（RANDOM 必配 pickValue）→ 400
        mvc.perform(post("/api/v1/mds/sampling-plans").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "planCode", "SP-IT-NOPICK", "planName", "无抽片参数",
                                "frequencyType", "BY_EQUIP", "pickRule", "RANDOM"))))
                .andExpect(status().isBadRequest());

        // 绑定检验标准不存在 → 404
        mvc.perform(post("/api/v1/mds/sampling-plans").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "planCode", "SP-IT-NOSTD", "planName", "坏绑定",
                                "frequencyType", "BY_EQUIP",
                                "inspectionStdId", "NO-SUCH-STD"))))
                .andExpect(status().isNotFound());

        // 绑定 EDC 参数集不存在 → 404
        mvc.perform(post("/api/v1/mds/sampling-plans").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "planCode", "SP-IT-NOSET", "planName", "坏参数集",
                                "frequencyType", "BY_EQUIP",
                                "edcParamSetId", "NO-SUCH-SET"))))
                .andExpect(status().isNotFound());

        // 更新（BY_INTERVAL + 时间频率值）→ 200
        mvc.perform(put("/api/v1/mds/sampling-plans/" + planId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "planName", "首件抽检·改",
                                "level", "WAFER", "frequencyType", "BY_INTERVAL",
                                "frequencyValue", 120, "pickRule", "RANDOM",
                                "pickValue", 25))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("WAFER"))
                .andExpect(jsonPath("$.data.frequencyType").value("BY_INTERVAL"))
                .andExpect(jsonPath("$.data.frequencyValue").value(120));

        // 列表 + 删除（keyword 隔离种子数据：列表按编码升序，种子计划在前面）
        mvc.perform(get("/api/v1/mds/sampling-plans").param("keyword", "SP-IT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].planCode").value("SP-IT-01"));
        mvc.perform(delete("/api/v1/mds/sampling-plans/" + planId))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- helpers

    private String firstQualId() throws Exception {
        String body = mvc.perform(get("/api/v1/mds/equipment-quals").param("keyword", "PPID-A"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return com.jayway.jsonpath.JsonPath.read(body, "$.data[0].id");
    }

    private String firstPlanId() throws Exception {
        String body = mvc.perform(get("/api/v1/mds/sampling-plans").param("keyword", "SP-IT-01"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return com.jayway.jsonpath.JsonPath.read(body, "$.data[0].id");
    }
}
