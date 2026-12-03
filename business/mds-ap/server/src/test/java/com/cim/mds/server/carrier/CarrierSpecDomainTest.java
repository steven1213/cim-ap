package com.cim.mds.server.carrier;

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
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 载具规格（Carrier Spec）集成测试（V45 域重写）：CRUD（全局唯一 409 / 字典校验 400）、
 * 更新（编码建后不可改）、阈值三列回显、关键字过滤、删除。
 *
 * <p>权限 {@code mds:carrier-spec:*}，认证关闭直通；carrierType/waferSize 传值走
 * 字典校验，测试库无字典种子 → 传任何值都 400（顺带验证守门存在），正常创建不传。
 * 演示规格种子（carrier-spec-demo）的 C25-6IN 可用作撞码用例。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mds-carrier-it;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration",
        "cim.notify.enabled=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CarrierSpecDomainTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    private static String specAId;
    private static String specBId;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Order(1)
    void specCrudAndGuards() throws Exception {
        // 与演示种子撞码 → 409
        mvc.perform(post("/api/v1/mds/carrier-specs").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "specCode", "C25-6IN", "specName", "撞码规格"))))
                .andExpect(status().isConflict());

        // carrierType 非法（测试库无字典种子 → 任何值都不在字典内）→ 400
        mvc.perform(post("/api/v1/mds/carrier-specs").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "specCode", "CS-T0", "specName", "坏字典",
                                "carrierType", "NOT_IN_DICT"))))
                .andExpect(status().isBadRequest());

        // 正常创建（不传字典字段，测试零字典依赖）——三大阈值全量带入
        specAId = create(Map.of("specCode", "CS-T01", "specName", "测试花篮规格",
                "capacity", 25, "cleanLimit", 50, "useCountLimit", 20,
                "usageTimeLimitMinutes", 2400));
        specBId = create(Map.of("specCode", "CS-T02", "specName", "测试光罩盒规格",
                "capacity", 2));

        // 更新（specCode 建后不可改：请求里带也不生效）+ 阈值回显
        mvc.perform(put("/api/v1/mds/carrier-specs/" + specAId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "specCode", "CS-HACKED", "specName", "测试花篮规格·改",
                                "cleanLimit", 80, "useCountLimit", 30))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.specCode").value("CS-T01"))
                .andExpect(jsonPath("$.data.specName").value("测试花篮规格·改"))
                .andExpect(jsonPath("$.data.cleanLimit").value(80))
                .andExpect(jsonPath("$.data.useCountLimit").value(30));

        // 关键字过滤（按规格码精确段命中，避开演示种子名称撞词）
        mvc.perform(get("/api/v1/mds/carrier-specs").param("keyword", "CS-T02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].specCode").value("CS-T02"));
    }

    @Test
    @Order(2)
    void specDelete() throws Exception {
        mvc.perform(delete("/api/v1/mds/carrier-specs/" + specBId))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/mds/carrier-specs/" + specAId))
                .andExpect(status().isOk());
        // 删除后再查列表：演示种子 2 条仍在（软删不回显）
        mvc.perform(get("/api/v1/mds/carrier-specs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    private String create(Map<String, ?> body) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/mds/carrier-specs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        String json = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = om.readTree(json).path("data").path("id").asText();
        assertThat(id).isNotBlank();
        return id;
    }
}
