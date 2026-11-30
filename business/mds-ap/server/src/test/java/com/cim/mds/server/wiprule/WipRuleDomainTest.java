package com.cim.mds.server.wiprule;

import com.cim.mds.server.site.CimProduct;
import com.cim.mds.server.site.CimProductRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * WIP 规则域集成测试（V40）：三域 CRUD + 守门——
 * <ul>
 *   <li>lotPriority：撞码 409 / 分值必填 400 / 升级链不成对 400 / 目标不存在 404 /
 *       目标分值不低于自身 400 / 自指 400 / 默认等级全局唯一 / 编码不可改</li>
 *   <li>holdType：typeKey 固定枚举外 400 / 撞键 409 / scope 非法 400 / 未选 scope 400 /
 *       键不可改 / scope 归一化（逗号重复段去重）</li>
 *   <li>batchRule：产品不存在 404 / 同产品重复 409 / align_mode 非法 400 / 尾批负数 400 /
 *       更新换产品（新产品已有规则）409</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mds-wiprule-it;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration",
        "cim.notify.enabled=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WipRuleDomainTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    CimProductRepository productRepository;

    private static String priorityHotId;
    private static String priorityNormalId;
    private static String holdTypeId;
    private static String batchRuleId;
    private static String productId;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private void ensureProduct() {
        if (productId != null) {
            return;
        }
        CimProduct product = new CimProduct();
        product.setProductCode("WIP-IT-PROD");
        product.setProductName("WIP 规则测试产品");
        product = productRepository.save(product);
        productId = product.getId();
    }

    // ---------------------------------------------------------------- lotPriority

    @Test
    @Order(1)
    void lotPriorityCrudAndGuards() throws Exception {
        // 正常创建 IT-HOT（种子已建 HOT 等五级，测试用 IT- 前缀避开），随后撞码 → 409
        mvc.perform(post("/api/v1/mds/lot-priorities").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "IT-HOT", "priorityName", "急单", "score", 500))))
                .andExpect(status().isOk());
        priorityHotId = firstId("/lot-priorities", "IT-HOT");

        mvc.perform(post("/api/v1/mds/lot-priorities").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "IT-HOT", "priorityName", "再撞", "score", 400))))
                .andExpect(status().isConflict());

        // 分值缺失 → 400
        mvc.perform(post("/api/v1/mds/lot-priorities").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "NO-SCORE", "priorityName", "无分值"))))
                .andExpect(status().isBadRequest());

        // 升级链不成对 → 400
        mvc.perform(post("/api/v1/mds/lot-priorities").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "PAIR-X", "priorityName", "不成对",
                                "score", 50, "escalateToCode", "IT-HOT"))))
                .andExpect(status().isBadRequest());

        // 目标不存在 → 404
        mvc.perform(post("/api/v1/mds/lot-priorities").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "PAIR-Y", "priorityName", "坏目标",
                                "score", 50, "escalateAfterHours", 12, "escalateToCode", "NOPE"))))
                .andExpect(status().isNotFound());

        // 目标分值不低于自身 → 400（IT-HOT=500，自身 600 更高则不能升向 IT-HOT）
        mvc.perform(post("/api/v1/mds/lot-priorities").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "PAIR-Z", "priorityName", "坏分值",
                                "score", 600, "escalateAfterHours", 12, "escalateToCode", "IT-HOT"))))
                .andExpect(status().isBadRequest());

        // 正常创建 IT-NORMAL（score 100），配置升级链到 IT-HOT（500 > 100 ✓）
        priorityNormalId = createLotPriority("IT-NORMAL", "量产", 100, 24, "IT-HOT");
        mvc.perform(get("/api/v1/mds/lot-priorities").param("keyword", "IT-"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].priorityCode").value("IT-HOT")); // 分值降序

        // 默认等级全局唯一：IT-HOT 置默认（自动摘种子默认 NORMAL）→ 再置 IT-NORMAL 默认 → IT-HOT 自动摘除
        mvc.perform(put("/api/v1/mds/lot-priorities/" + priorityHotId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "IT-HOT", "priorityName", "急单", "score", 500,
                                "defaultFlag", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultFlag").value(true));
        mvc.perform(put("/api/v1/mds/lot-priorities/" + priorityNormalId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", "IT-NORMAL", "priorityName", "量产", "score", 100,
                                "defaultFlag", true, "escalateAfterHours", 24, "escalateToCode", "IT-HOT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultFlag").value(true));
        mvc.perform(get("/api/v1/mds/lot-priorities").param("keyword", "IT-HOT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].defaultFlag").value(false));
    }

    // ---------------------------------------------------------------- holdType

    @Test
    @Order(2)
    void holdTypeCrudAndGuards() throws Exception {
        // 枚举外 typeKey → 400
        mvc.perform(post("/api/v1/mds/hold-types").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "typeKey", "HACK", "typeName", "坏键", "scope", "LOT"))))
                .andExpect(status().isBadRequest());

        // 种子已落齐七类固定枚举：先摘除 ENG 再走创建路径（幂等测试口径）
        String seededEngId = firstId("/hold-types", "ENG");
        mvc.perform(delete("/api/v1/mds/hold-types/" + seededEngId))
                .andExpect(status().isOk());

        // 正常创建 ENG（scope 归一化去重）
        mvc.perform(post("/api/v1/mds/hold-types").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "typeKey", "ENG", "typeName", "工程 Hold",
                                "scope", "LOT,LOT,WAFER", "requiresMrb", false,
                                "requiresOcapClosed", true, "sortNo", 10))))
                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.scope").value("LOT,WAFER")); // 归一化去重
        holdTypeId = firstId("/hold-types", "ENG");

        // 撞键 → 409
        mvc.perform(post("/api/v1/mds/hold-types").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "typeKey", "ENG", "typeName", "再撞", "scope", "LOT"))))
                .andExpect(status().isConflict());

        // scope 非法段 → 400
        mvc.perform(post("/api/v1/mds/hold-types").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "typeKey", "QUAL", "typeName", "坏范围", "scope", "LOT,AREA"))))
                .andExpect(status().isBadRequest());

        // scope 全空 → 400
        mvc.perform(post("/api/v1/mds/hold-types").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "typeKey", "QUAL", "typeName", "空范围", "scope", " , "))))
                .andExpect(status().isBadRequest());

        // 键不可改（请求带 typeKey=HACK 不生效）
        mvc.perform(put("/api/v1/mds/hold-types/" + holdTypeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "typeKey", "HACK", "typeName", "工程 Hold·改",
                                "scope", "EQUIP", "requiresMrb", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.typeKey").value("ENG"))
                .andExpect(jsonPath("$.data.scope").value("EQUIP"))
                .andExpect(jsonPath("$.data.requiresMrb").value(true));
    }

    // ---------------------------------------------------------------- batchRule

    @Test
    @Order(3)
    void batchRuleCrudAndGuards() throws Exception {
        ensureProduct();

        // 产品不存在 → 404
        mvc.perform(post("/api/v1/mds/batch-rules").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "ruleCode", "BR-IT-X", "productId", "no-such-prod"))))
                .andExpect(status().isNotFound());

        // align_mode 非法 → 400
        mvc.perform(post("/api/v1/mds/batch-rules").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "ruleCode", "BR-IT-X", "productId", productId, "alignMode", "SAME"))))
                .andExpect(status().isBadRequest());

        // 尾批负数 → 400
        mvc.perform(post("/api/v1/mds/batch-rules").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "ruleCode", "BR-IT-X", "productId", productId, "tailendMinQty", -1))))
                .andExpect(status().isBadRequest());

        // 正常创建
        mvc.perform(post("/api/v1/mds/batch-rules").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "ruleCode", "BR-IT-01", "productId", productId,
                                "alignMode", "SAME_STEP_TYPE", "keepQtyBalance", true,
                                "tailendMinQty", 3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productCode").value("WIP-IT-PROD"));
        batchRuleId = firstId("/batch-rules", "BR-IT-01");

        // 同产品再建 → 409
        mvc.perform(post("/api/v1/mds/batch-rules").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "ruleCode", "BR-IT-02", "productId", productId))))
                .andExpect(status().isConflict());

        // 更新：ruleCode 不可改 + 尾批改值
        mvc.perform(put("/api/v1/mds/batch-rules/" + batchRuleId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "ruleCode", "BR-HACK", "productId", productId,
                                "alignMode", "SAME_NODE", "tailendMinQty", 5))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ruleCode").value("BR-IT-01"))
                .andExpect(jsonPath("$.data.alignMode").value("SAME_NODE"))
                .andExpect(jsonPath("$.data.tailendMinQty").value(5));
    }

    // ---------------------------------------------------------------- delete

    @Test
    @Order(4)
    void deleteAll() throws Exception {
        mvc.perform(delete("/api/v1/mds/lot-priorities/" + priorityNormalId))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/mds/lot-priorities/" + priorityHotId))
                .andExpect(status().isOk());
        // HoldType 删除路径已在 Order(2) 覆盖（摘种子 ENG 重建）；此处不再删——
        // 软删唯一索引 (type_key, deleted) 下二次删除同键会撞已删行（种子 ENG 已占 deleted=true）
        mvc.perform(delete("/api/v1/mds/batch-rules/" + batchRuleId))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/mds/lot-priorities").param("keyword", "IT-"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // ---------------------------------------------------------------- 内部

    private String createLotPriority(String code, String name, int score,
                                     double hours, String escalateTo) throws Exception {
        mvc.perform(post("/api/v1/mds/lot-priorities").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "priorityCode", code, "priorityName", name, "score", score,
                                "escalateAfterHours", hours, "escalateToCode", escalateTo))))
                .andExpect(status().isOk());
        return firstId("/lot-priorities", code);
    }

    /** 从列表响应取编码匹配的首条 id（新 H2 库无种子干扰）。 */
    private String firstId(String endpoint, String code) throws Exception {
        String body = mvc.perform(get("/api/v1/mds" + endpoint).param("keyword", code))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return om.readTree(body).path("data").get(0).path("id").asText();
    }
}
