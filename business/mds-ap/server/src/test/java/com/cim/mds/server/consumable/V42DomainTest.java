package com.cim.mds.server.consumable;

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
 * V42 评审 P2 集成测试：物料别名 + 产品数量口径/Pilot 配对——
 * <ul>
 *   <li>materialAlias：耗材不存在 404 / 类型枚举外 400 / 三元撞重 409 / 编码建后可改
 *       （更新换三元判重）/ 反查口径（aliasCode 列表）</li>
 *   <li>product：qtyUnitMode 枚举外 400 / Pilot 成对守门 400 / Pilot 正数守门 400 /
 *       正常创建（WAFER 默认 + Pilot 配对落库）</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mds-v42-it;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration",
        "cim.notify.enabled=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class V42DomainTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    CimConsumableRepository consumableRepository;
    @Autowired
    CimProductRepository productRepository;

    private static String consumableId;
    private static String aliasId;
    private static String productId;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private void ensureConsumable() {
        if (consumableId != null) {
            return;
        }
        CimConsumable c = new CimConsumable();
        c.setConsCode("CONS-ALIAS-IT");
        c.setConsName("别名测试耗材");
        c.setUnit("EA");
        c.setLifeType("NONE");
        c.setMaterialKind(CimConsumable.KIND_CONSUMABLE);
        c.setLifecycle(CimConsumable.LC_ACTIVE);
        consumableId = consumableRepository.save(c).getId();
    }

    // ---------------------------------------------------------------- materialAlias

    @Test
    @Order(1)
    void materialAliasCrudAndGuards() throws Exception {
        ensureConsumable();

        // 正常创建（ERP 料号）
        mvc.perform(post("/api/v1/mds/material-aliases").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "consumableId", consumableId, "aliasType", "ERP", "aliasCode", "ERP-0001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consCode").value("CONS-ALIAS-IT"))
                .andExpect(jsonPath("$.data.aliasType").value("ERP"));
        aliasId = firstAliasId();

        // 三元撞重 → 409
        mvc.perform(post("/api/v1/mds/material-aliases").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "consumableId", consumableId, "aliasType", "ERP", "aliasCode", "ERP-0001"))))
                .andExpect(status().isConflict());

        // 类型枚举外 → 400
        mvc.perform(post("/api/v1/mds/material-aliases").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "consumableId", consumableId, "aliasType", "OCTOPUS", "aliasCode", "X-1"))))
                .andExpect(status().isBadRequest());

        // 耗材不存在 → 404
        mvc.perform(post("/api/v1/mds/material-aliases").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "consumableId", "no-such-cons", "aliasType", "ERP", "aliasCode", "X-2"))))
                .andExpect(status().isNotFound());

        // 同耗材不同类型并存（厂商料号）
        mvc.perform(post("/api/v1/mds/material-aliases").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "consumableId", consumableId, "aliasType", "VENDOR", "aliasCode", "VD-771"))))
                .andExpect(status().isOk());

        // 更新换编码撞重（更新成 VD-771/VENDOR → 三元已存在）→ 409
        mvc.perform(put("/api/v1/mds/material-aliases/" + aliasId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "consumableId", consumableId, "aliasType", "VENDOR", "aliasCode", "VD-771"))))
                .andExpect(status().isConflict());

        // 更新合法（换类型不撞）→ 200
        mvc.perform(put("/api/v1/mds/material-aliases/" + aliasId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "consumableId", consumableId, "aliasType", "INTERNAL", "aliasCode", "ERP-0001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.aliasType").value("INTERNAL"));

        // 反查口径：aliasCode 列表过滤
        mvc.perform(get("/api/v1/mds/material-aliases").param("keyword", "VD-771"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].aliasCode").value("VD-771"));

        // 删除
        mvc.perform(delete("/api/v1/mds/material-aliases/" + aliasId))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- product caliber

    @Test
    @Order(2)
    void productQtyCaliberAndPilotGuards() throws Exception {
        // qtyUnitMode 枚举外 → 400
        mvc.perform(post("/api/v1/mds/products").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "productName", "口径坏产品", "qtyUnitMode", "BOX"))))
                .andExpect(status().isBadRequest());

        // Pilot 不成对 → 400
        mvc.perform(post("/api/v1/mds/products").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "productName", "Pilot 不成对", "pilotQty", 3))))
                .andExpect(status().isBadRequest());

        // Pilot 非正数 → 400
        mvc.perform(post("/api/v1/mds/products").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "productName", "Pilot 非正数", "pilotQty", 0, "pilotEveryN", 10))))
                .andExpect(status().isBadRequest());

        // 正常创建：DIE 口径 + Pilot 配对（productCode 手填：测试库无命名规则）
        mvc.perform(post("/api/v1/mds/products").contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "productCode", "V42-PROD-01", "productName", "V42 口径产品",
                                "qtyUnitMode", "DIE", "pilotQty", 2, "pilotEveryN", 20))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qtyUnitMode").value("DIE"))
                .andExpect(jsonPath("$.data.pilotQty").value(2))
                .andExpect(jsonPath("$.data.pilotEveryN").value(20));
        productId = firstProductId();

        // 更新改回 WAFER + 摘 Pilot
        mvc.perform(put("/api/v1/mds/products/" + productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "productName", "V42 口径产品·改", "qtyUnitMode", "WAFER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qtyUnitMode").value("WAFER"))
                .andExpect(jsonPath("$.data.pilotQty").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.pilotEveryN").value(org.hamcrest.Matchers.nullValue()));
    }

    // ---------------------------------------------------------------- helpers

    private String firstAliasId() throws Exception {
        String body = mvc.perform(get("/api/v1/mds/material-aliases").param("keyword", "ERP-0001"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return om.readTree(body).path("data").get(0).path("id").asText();
    }

    private String firstProductId() throws Exception {
        String body = mvc.perform(get("/api/v1/mds/products").param("keyword", "V42"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return om.readTree(body).path("data").get(0).path("id").asText();
    }
}
