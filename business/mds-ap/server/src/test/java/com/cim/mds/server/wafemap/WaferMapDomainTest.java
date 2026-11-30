package com.cim.mds.server.wafemap;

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
 * Wafer Map 模板集成测试（V44 收官轮）：CRUD（编码唯一 409 / 网格口径 400 /
 * 枚举与字典校验 400）、template_code 建后不可改、软删后再建同码放行。
 *
 * <p>权限 {@code mds:waferMap:*}，认证关闭直通；WipRuleDemoSeed 种子
 * WM-6IN-STD 在测试库同样落库（幂等 ensure），撞码断言直接吃种子。
 * IT- 前缀编码避撞种子（约定见 WipRuleDomainTest）。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mds-wafermap-it;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration",
        "cim.notify.enabled=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WaferMapDomainTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    private static String templateId;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Order(1)
    void waferMapCrudAndGuards() throws Exception {
        // 撞种子码 → 409
        mvc.perform(post("/api/v1/mds/wafer-map-templates").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "templateCode", "WM-6IN-STD", "templateName", "撞码模板",
                                "gridRows", 10, "gridCols", 10))))
                .andExpect(status().isConflict());

        // 网格口径：行数 0 → 400
        mvc.perform(post("/api/v1/mds/wafer-map-templates").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "templateCode", "WM-IT-0", "templateName", "坏网格",
                                "gridRows", 0, "gridCols", 10))))
                .andExpect(status().isBadRequest());

        // 边缘方向非法枚举 → 400
        mvc.perform(post("/api/v1/mds/wafer-map-templates").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "templateCode", "WM-IT-0", "templateName", "坏边缘",
                                "gridRows", 10, "gridCols", 10,
                                "notchOrFlat", "ROUND"))))
                .andExpect(status().isBadRequest());

        // waferSize 不在字典（测试库无字典种子）→ 400
        mvc.perform(post("/api/v1/mds/wafer-map-templates").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "templateCode", "WM-IT-0", "templateName", "坏尺寸",
                                "gridRows", 10, "gridCols", 10,
                                "waferSize", "NOT_IN_DICT"))))
                .andExpect(status().isBadRequest());

        // 正常创建（全字段）
        templateId = create(Map.of(
                "templateCode", "WM-IT-T01", "templateName", "测试模板",
                "waferSize", "6", "gridRows", 13, "gridCols", 13,
                "dieWidthUm", 8000, "dieHeightUm", 8000,
                "notchOrFlat", "FLAT", "dieOrigin", "UPPER_LEFT", "enabled", true));

        // 更新（template_code 建后不可改；PUT 全量替换语义，与前端一致补全字段）
        mvc.perform(put("/api/v1/mds/wafer-map-templates/" + templateId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "templateCode", "WM-HACKED", "templateName", "测试模板·改",
                                "waferSize", "6",
                                "gridRows", 21, "gridCols", 17))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.templateCode").value("WM-IT-T01"))
                .andExpect(jsonPath("$.data.templateName").value("测试模板·改"))
                .andExpect(jsonPath("$.data.gridRows").value(21))
                .andExpect(jsonPath("$.data.gridCols").value(17));
    }

    @Test
    @Order(2)
    void listFilterAndDelete() throws Exception {
        // 尺寸过滤 + 关键字
        MvcResult result = mvc.perform(get("/api/v1/mds/wafer-map-templates")
                        .param("waferSize", "6").param("keyword", "WM-IT-T01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].templateCode").value("WM-IT-T01"))
                .andReturn();
        String json = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(om.readTree(json).path("data").size()).isEqualTo(1);

        // 删除后列表不再出现
        mvc.perform(delete("/api/v1/mds/wafer-map-templates/" + templateId))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/mds/wafer-map-templates").param("keyword", "WM-IT-T01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        // 软删后同码可重建（UK 带 deleted 维度）
        templateId = create(Map.of(
                "templateCode", "WM-IT-T01", "templateName", "测试模板·重建",
                "gridRows", 1, "gridCols", 1));
        assertThat(templateId).isNotBlank();
    }

    private String create(Map<String, ?> body) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/mds/wafer-map-templates")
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
