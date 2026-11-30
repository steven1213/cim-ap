package com.cim.mds.server.flow;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * V43 流程结构增强集成测试（设计评审 docs/business/mds-ap/server/v43-subflow-design.md）：
 * Step Logical Name（flow 内唯一/空回退/集成面透出）+ SUBFLOW 运行时展开
 * （壳保留、layer/parentStepCode/path 标注、未 ACTIVE 容错不展开）。
 *
 * <p>认证关闭直通；独立 H2 库名（各测类隔离）。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mds-flow-v43;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration",
        "cim.notify.enabled=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FlowV43Test {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    private static boolean namingReady = false;
    private static boolean groupReady = false;
    private static String childId;
    private static String childCode;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    // ---------------------------------------------------------------- helpers

    private void ensureNaming() throws Exception {
        if (namingReady) {
            return;
        }
        mvc.perform(post("/api/v1/mds/naming-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "objectType", "FLOW",
                                "ruleName", "流程编码",
                                "segments", java.util.List.of(
                                        Map.of("type", "LITERAL", "text", "FL", "length", 2),
                                        Map.of("type", "SEQ", "length", 2, "start", 1, "scope", "GLOBAL")),
                                "enabled", true))))
                .andReturn();
        namingReady = true;
    }

    /** 新建流程，返回 id 与 flowCode。 */
    private String[] createFlow(String name) throws Exception {
        ensureNaming();
        MvcResult result = mvc.perform(post("/api/v1/mds/flows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("flowName", name))))
                .andReturn();
        var node = om.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data");
        return new String[] {node.path("id").asText(), node.path("flowCode").asText()};
    }

    private String saveCanvas(String id, String xml) throws Exception {
        MvcResult result = mvc.perform(put("/api/v1/mds/flows/" + id + "/canvas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("xml", xml))))
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String getJson(String url) throws Exception {
        MvcResult result = mvc.perform(get(url)).andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** 业务节点补 STEP 级指派（真幂等：先查已有行）。 */
    private void ensureAssigns(String id) throws Exception {
        if (!groupReady) {
            mvc.perform(post("/api/v1/mds/tool-groups")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(om.writeValueAsString(Map.of(
                                    "groupCode", "TG-V43", "groupName", "V43 测试组",
                                    "classCode", "ET-ETCH", "enabled", true))))
                    .andReturn();
            groupReady = true;
        }
        String detail = getJson("/api/v1/mds/flows/" + id);
        var steps = om.readTree(detail).path("data").path("steps");
        for (var step : steps) {
            String type = step.path("stepType").asText();
            if (!"PROCESS".equals(type) && !"INSPECT".equals(type) && !"REWORK".equals(type)) {
                continue;
            }
            String nodeId = step.path("nodeId").asText();
            String existing = getJson("/api/v1/mds/flows/" + id + "/steps/" + nodeId + "/assigns");
            boolean present = om.readTree(existing).path("data").findValues("assignRef")
                    .stream().anyMatch(v -> "TG-V43".equals(v.asText()));
            if (present) {
                continue;
            }
            mvc.perform(post("/api/v1/mds/flows/" + id + "/steps/" + nodeId + "/assigns")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(om.writeValueAsString(Map.of(
                                    "assignType", "GROUP", "assignRef", "TG-V43",
                                    "recipeRule", "GENERATE", "priority", 100))))
                    .andReturn();
        }
    }

    /** 冻结 + 激活（validate VALID 硬闸）。 */
    private void freezeAndActivate(String id) throws Exception {
        ensureAssigns(id);
        mvc.perform(post("/api/v1/mds/flows/" + id + "/validate")).andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mvc.perform(post("/api/v1/mds/flows/" + id + "/freeze")).andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mvc.perform(post("/api/v1/mds/flows/" + id + "/activate")).andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    }

    /** 子流程画布：START → OPE010(LITHO-01) → OPE020(LITHO-02) → END。 */
    private static final String CHILD_XML = """
            <canvas version="1">
              <nodes>
                <node id="c1" stepCode="START" stepType="START" x="40" y="200"/>
                <node id="c2" stepCode="OPE010" stepName="清洗" logicalName="CLEAN-01" stepType="PROCESS" x="180" y="200"/>
                <node id="c3" stepCode="OPE020" stepName="烘干" logicalName="DRY-01" stepType="PROCESS" x="340" y="200"/>
                <node id="c4" stepCode="END" stepType="END" x="500" y="200"/>
              </nodes>
              <edges>
                <edge id="e1" from="c1" to="c2" edgeType="MAIN"/>
                <edge id="e2" from="c2" to="c3" edgeType="MAIN"/>
                <edge id="e3" from="c3" to="c4" edgeType="MAIN"/>
              </edges>
            </canvas>
            """;

    // ---------------------------------------------------------------- cases

    @Test
    @Order(1)
    void logicalNameSaveUniquenessAndFallback() throws Exception {
        // 子流程建好并激活（后续展开用）
        String[] child = createFlow("V43 子流程-清洗烘干");
        childId = child[0];
        childCode = child[1];
        assertThat(saveCanvas(childId, CHILD_XML)).contains("\"code\":0");
        freezeAndActivate(childId);

        // steps 解析产物透出 logicalName
        String steps = getJson("/api/v1/mds/flows/" + childId);
        assertThat(om.readTree(steps).path("data").path("steps").get(1).path("logicalName").asText())
                .isEqualTo("CLEAN-01");
        // START 未配置逻辑名 → 空（消费侧回退 step_code；NullNode.asText 为 "null"）
        assertThat(om.readTree(steps).path("data").path("steps").get(0).path("logicalName").asText())
                .isIn("", "null");

        // flow 内撞名 → 409（DATA_DUPLICATE=2003）
        String dup = """
                <canvas version="1">
                  <nodes>
                    <node id="d1" stepCode="START" stepType="START" x="40" y="200"/>
                    <node id="d2" stepCode="OPE010" stepName="甲" logicalName="CLEAN-01" stepType="PROCESS" x="180" y="200"/>
                    <node id="d3" stepCode="OPE020" stepName="乙" logicalName="CLEAN-01" stepType="PROCESS" x="340" y="200"/>
                    <node id="d4" stepCode="END" stepType="END" x="500" y="200"/>
                  </nodes>
                  <edges>
                    <edge id="e1" from="d1" to="d2" edgeType="MAIN"/>
                    <edge id="e2" from="d2" to="d3" edgeType="MAIN"/>
                    <edge id="e3" from="d3" to="d4" edgeType="MAIN"/>
                  </edges>
                </canvas>
                """;
        String[] other = createFlow("V43 撞名流程");
        assertThat(saveCanvas(other[0], dup)).contains("\"code\":2003");
    }

    @Test
    @Order(2)
    void subflowExpansionWithLayerContext() throws Exception {
        // 主流程：START → OPE010(logicalName=MAIN-01) → SUB01(壳→childCode) → END
        String[] main = createFlow("V43 主流程");
        String mainXml = """
                <canvas version="1">
                  <nodes>
                    <node id="m1" stepCode="START" stepType="START" x="40" y="200"/>
                    <node id="m2" stepCode="OPE010" stepName="氧化" logicalName="MAIN-01" stepType="PROCESS" x="180" y="200"/>
                    <node id="m3" stepCode="SUB01" stepName="清洗块" stepType="SUBFLOW" flowRef="%s" x="340" y="200"/>
                    <node id="m4" stepCode="END" stepType="END" x="500" y="200"/>
                  </nodes>
                  <edges>
                    <edge id="e1" from="m1" to="m2" edgeType="MAIN"/>
                    <edge id="e2" from="m2" to="m3" edgeType="MAIN"/>
                    <edge id="e3" from="m3" to="m4" edgeType="MAIN"/>
                  </edges>
                </canvas>
                """.formatted(childCode);
        assertThat(saveCanvas(main[0], mainXml)).contains("\"code\":0");

        // 非展开：只有主层 4 节点，子流程内部不可见
        String plain = getJson("/api/v1/mds/flows/" + main[0] + "/effective");
        assertThat(om.readTree(plain).path("data")).hasSize(4);

        // 展开：壳保留在原位 + 子流程全部内部节点（含 START/END）跟在壳后
        String expanded = getJson("/api/v1/mds/flows/" + main[0] + "/effective?expand=subflow");
        var nodes = om.readTree(expanded).path("data");
        assertThat(nodes).hasSize(8);
        // 壳：layer 1、path null
        assertThat(nodes.get(2).path("stepCode").asText()).isEqualTo("SUB01");
        assertThat(nodes.get(2).path("layer").asInt()).isEqualTo(1);
        assertThat(nodes.get(2).path("path").isNull()).isTrue();
        assertThat(nodes.get(2).path("flowRef").asText()).isEqualTo(childCode);
        // 内部步骤：layer 2、parentStepCode=SUB01、path=SUB01、logicalName 透出（子层 START 在前）
        assertThat(nodes.get(3).path("stepCode").asText()).isEqualTo("START");
        assertThat(nodes.get(4).path("stepCode").asText()).isEqualTo("OPE010");
        assertThat(nodes.get(4).path("layer").asInt()).isEqualTo(2);
        assertThat(nodes.get(4).path("parentStepCode").asText()).isEqualTo("SUB01");
        assertThat(nodes.get(4).path("path").asText()).isEqualTo("SUB01");
        assertThat(nodes.get(4).path("logicalName").asText()).isEqualTo("CLEAN-01");
        assertThat(nodes.get(5).path("logicalName").asText()).isEqualTo("DRY-01");
        assertThat(nodes.get(6).path("stepCode").asText()).isEqualTo("END");
        assertThat(nodes.get(6).path("layer").asInt()).isEqualTo(2);
        // 主流程 END 仍在主层（壳后）
        assertThat(nodes.get(7).path("stepCode").asText()).isEqualTo("END");
        assertThat(nodes.get(7).path("layer").asInt()).isEqualTo(1);
    }

    @Test
    @Order(3)
    void inactiveTargetShellKeptUnexpanded() throws Exception {
        // 目标未激活（UNFROZEN 草稿）→ 壳保留不展开（视图容错；发布守门保证 ACTIVE 后自然展开）
        String[] draft = createFlow("V43 未激活目标");
        assertThat(saveCanvas(draft[0], CHILD_XML.replace("CLEAN-01", "DRAFT-01"))).contains("\"code\":0");

        String[] main = createFlow("V43 主流程-容错");
        String mainXml = """
                <canvas version="1">
                  <nodes>
                    <node id="m1" stepCode="START" stepType="START" x="40" y="200"/>
                    <node id="m2" stepCode="SUB02" stepName="草稿块" stepType="SUBFLOW" flowRef="%s" x="180" y="200"/>
                    <node id="m3" stepCode="END" stepType="END" x="340" y="200"/>
                  </nodes>
                  <edges>
                    <edge id="e1" from="m1" to="m2" edgeType="MAIN"/>
                    <edge id="e2" from="m2" to="m3" edgeType="MAIN"/>
                  </edges>
                </canvas>
                """.formatted(draft[1]);
        assertThat(saveCanvas(main[0], mainXml)).contains("\"code\":0");

        String expanded = getJson("/api/v1/mds/flows/" + main[0] + "/effective?expand=subflow");
        var nodes = om.readTree(expanded).path("data");
        assertThat(nodes).hasSize(3); // 只有主层，壳不展开
        assertThat(nodes.get(1).path("stepCode").asText()).isEqualTo("SUB02");
        assertThat(nodes.get(1).path("layer").asInt()).isEqualTo(1);
    }
}
